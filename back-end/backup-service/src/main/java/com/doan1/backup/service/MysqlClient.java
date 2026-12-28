package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

@Component
public class MysqlClient {
  private final BackupProperties properties;
  private final BackupStateStore stateStore;

  public MysqlClient(BackupProperties properties, BackupStateStore stateStore) {
    this.properties = properties;
    this.stateStore = stateStore;
  }

  public String query(String sql) {
    BackupProperties.Mysql mysql = properties.mysql();
    return run(
        mysqlCommand(mysql.host(), mysql.port(), mysql.username(), sql),
        mysql.password(),
        null,
        null,
        Duration.ofSeconds(30));
  }

  public String queryRecovery(String sql) {
    BackupProperties.Recovery recovery = properties.recovery();
    return run(
        mysqlCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", sql),
        recovery.mysqlRootPassword(),
        null,
        null,
        Duration.ofSeconds(30));
  }

  interface Cursor extends AutoCloseable {
    String next();

    @Override
    default void close() {}
  }

  static final class CompareTimeout extends RuntimeException {}

  static long remaining(long deadline) {
    long nanos = deadline - System.nanoTime();
    if (nanos <= 0) throw new CompareTimeout();
    return nanos;
  }

  // --quick streams rows from the server. Do not buffer a table or leave raw data on disk.
  Cursor compareQuery(boolean recovery, String sql, long deadline) {
    remaining(deadline);
    var primary = properties.mysql();
    var replica = properties.recovery();
    var command =
        recovery
            ? mysqlCommand(replica.mysqlHost(), replica.mysqlPort(), "root", null)
            : mysqlCommand(primary.host(), primary.port(), primary.username(), null);
    command.addAll(
        List.of(
            "--quick",
            "--raw",
            "--skip-reconnect",
            "--default-character-set=utf8mb4",
            "-e",
            "SET SESSION time_zone='+00:00'; SET SESSION max_sort_length=8192; " + sql));
    var builder = isolatedCommand(command);
    builder
        .environment()
        .put("MYSQL_PWD", recovery ? replica.mysqlRootPassword() : primary.password());
    try {
      Process child = builder.start();
      var timer = Executors.newSingleThreadScheduledExecutor();
      timer.schedule(
          () -> {
            child.destroyForcibly();
          },
          Math.max(0, deadline - System.nanoTime()),
          TimeUnit.NANOSECONDS);
      return new Cursor() {
        private final BufferedReader reader = child.inputReader(StandardCharsets.UTF_8);

        @Override
        public String next() {
          remaining(deadline);
          try {
            String line = reader.readLine();
            if (line == null && child.waitFor() != 0) {
              remaining(deadline);
              throw new IllegalStateException("COMPARE_QUERY_FAILED");
            }
            remaining(deadline);
            return line;
          } catch (IOException failure) {
            remaining(deadline);
            throw new IllegalStateException("COMPARE_READ_FAILED");
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("COMPARE_INTERRUPTED");
          }
        }

        @Override
        public void close() {
          timer.shutdownNow();
          child.destroyForcibly();
          try {
            reader.close();
          } catch (IOException ignored) {
            // The process may have already been terminated by the deadline.
          }
        }
      };
    } catch (IOException failure) {
      throw new IllegalStateException("COMPARE_CLIENT_UNAVAILABLE");
    }
  }

  public void dump(Path output) {
    BackupProperties.Mysql mysql = properties.mysql();
    List<String> command =
        new ArrayList<>(
            List.of(
                "mysqldump",
                "-h",
                mysql.host(),
                "-P",
                Integer.toString(mysql.port()),
                "-u",
                mysql.username(),
                "--single-transaction",
                "--source-data=2",
                "--routines",
                "--triggers",
                "--events",
                "--no-tablespaces",
                "--set-gtid-purged=OFF",
                "--databases"));
    command.addAll(BackupService.DATABASES);
    run(command, mysql.password(), null, output, Duration.ofHours(2));
  }

  public void dumpRecoveryDatabase(String database, Path output) {
    BackupProperties.Recovery recovery = properties.recovery();
    run(
        dumpCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", database),
        recovery.mysqlRootPassword(),
        null,
        output,
        Duration.ofHours(2));
  }

  private List<String> dumpCommand(String host, int port, String username, String database) {
    return new ArrayList<>(
        List.of(
            "mysqldump",
            "-h",
            host,
            "-P",
            Integer.toString(port),
            "-u",
            username,
            "--single-transaction",
            "--routines",
            "--triggers",
            "--events",
            "--no-tablespaces",
            "--set-gtid-purged=OFF",
            database));
  }

  public void executePrimarySql(String sql) {
    BackupProperties.Mysql mysql = properties.mysql();
    run(
        mysqlCommand(mysql.host(), mysql.port(), mysql.username(), sql),
        mysql.password(),
        null,
        null,
        Duration.ofSeconds(30));
  }

  RecoverySession reserveRecovery() throws IOException {
    var recovery = properties.recovery();
    if (!"mysql-recovery".equals(recovery.mysqlHost())
        || recovery.mysqlPort() != 3306
        || recovery.mysqlHost().equalsIgnoreCase(properties.mysql().host()))
      throw new IllegalStateException("UNSAFE_RECOVERY_TARGET");
    var args = mysqlCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", null);
    args.addAll(
        List.of(
            "--unbuffered",
            "--binary-mode",
            "--skip-reconnect",
            "--default-character-set=utf8mb4"));
    var command = isolatedCommand(args);
    command.environment().put("MYSQL_PWD", recovery.mysqlRootPassword());
    return new RecoverySession(command);
  }

  static ProcessBuilder binlogCommand(Path dir, long start, BinlogReplayPlan replay) {
    var command =
        new ArrayList<>(
            List.of(
                "mysqlbinlog",
                "--no-defaults",
                "--verify-binlog-checksum",
                "--skip-gtids",
                "--start-position=" + start,
                "--stop-position=" + replay.stopPosition()));
    replay.replayFiles(dir).forEach(file -> command.add(file.toString()));
    return isolatedCommand(command);
  }

  static ProcessBuilder isolatedCommand(List<String> command) {
    var builder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
    builder
        .environment()
        .keySet()
        .removeIf(name -> !name.equalsIgnoreCase("PATH") && !name.equalsIgnoreCase("SystemRoot"));
    builder.environment().put("TZ", "UTC");
    return builder;
  }

  /**
   * Decode the complete prefix before opening the import session. Never pipe partial output to
   * MySQL.
   */
  static void appendReplay(Path sql, long start, BinlogReplayPlan replay) throws IOException {
    var command = binlogCommand(sql.getParent(), start, replay);
    Process decoder = command.start();
    var timer = Executors.newSingleThreadScheduledExecutor();
    timer.schedule(
        () -> {
          decoder.destroyForcibly();
        },
        2,
        TimeUnit.HOURS);
    try (var input = decoder.getInputStream();
        var output = Files.newOutputStream(sql, java.nio.file.StandardOpenOption.APPEND)) {
      output.write('\n');
      long length = input.transferTo(output);
      if (decoder.waitFor() != 0 || length == 0)
        throw new IllegalStateException("BINLOG_DECODE_FAILED");
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IOException("Replay preparation interrupted.", interrupted);
    } finally {
      decoder.destroyForcibly();
      timer.shutdownNow();
    }
  }

  /** Keep GET_LOCK, target check, dump, optional replay and verification on one session. */
  public static Map<String, Long> importPrepared(
      ProcessBuilder command,
      String probe,
      Consumer<String> validate,
      Path dump,
      RecoveryPlanner.Plan plan,
      RecoveryAudit audit)
      throws IOException, InterruptedException {
    Process child = command.start();
    var timer = Executors.newSingleThreadScheduledExecutor();
    var deadline =
        timer.schedule(
            () -> {
              child.destroyForcibly();
            },
            15,
            TimeUnit.SECONDS);
    try (BufferedReader output = child.inputReader(StandardCharsets.UTF_8);
        OutputStream input = child.getOutputStream()) {
      input.write((probe.strip() + ";\n").getBytes(StandardCharsets.UTF_8));
      input.flush();
      String identity = output.readLine();
      if (identity == null) throw new IOException("Unable to inspect recovery connection.");
      validate.accept(identity);
      deadline.cancel(false);
      timer.schedule(
          () -> {
            child.destroyForcibly();
          },
          2,
          TimeUnit.HOURS);
      audit.begin(plan);
      Files.copy(dump, input);
      // mysqlbinlog can set pseudo_thread_id, changing CONNECTION_ID() without changing
      // lock ownership. RELEASE_LOCK returns 1 only to the owning session after readback.
      input.write(
          ("\n"
                  + RecoveryExecutor.verificationSql()
                  + "SELECT RELEASE_LOCK('doan1_recovery'),@@server_uuid;\n")
              .getBytes(StandardCharsets.UTF_8));
      input.close();
      var lines = new ArrayList<String>();
      for (String line; (line = output.readLine()) != null; ) {
        if (lines.size() > plan.tables().size() + plan.databases().size() || line.length() > 256)
          throw new IllegalStateException("UNEXPECTED_IMPORT_OUTPUT");
        lines.add(line);
      }
      if (child.waitFor() != 0) throw new IllegalStateException("IMPORT_OR_VERIFICATION_FAILED");
      if (lines.isEmpty() || !lines.removeLast().equalsIgnoreCase("1\t" + plan.targetUuid())) {
        throw new IllegalStateException("LOCK_OR_TARGET_CHANGED");
      }
      var rows = RecoveryExecutor.verify(plan, lines);
      audit.verified(plan);
      return rows;
    } finally {
      child.destroyForcibly();
      timer.shutdownNow();
    }
  }

  private List<String> mysqlCommand(String host, int port, String username, String sql) {
    List<String> command =
        new ArrayList<>(
            List.of("mysql", "-h", host, "-P", Integer.toString(port), "-u", username, "-N", "-B"));
    if (sql != null) {
      command.add("-e");
      command.add(sql);
    }
    return command;
  }

  private String run(
      List<String> command, String password, Path input, Path output, Duration timeout) {
    Process process = null;
    try (var workspace = output == null ? BackupWorkspace.create(stateStore.workDir()) : null) {
      Path destination = output == null ? workspace.directory().resolve("output.tmp") : output;
      Files.createDirectories(destination.getParent());
      ProcessBuilder builder = isolatedCommand(command);
      if (input != null) {
        builder.redirectInput(input.toFile());
      }
      builder.redirectOutput(destination.toFile());
      if (password != null) {
        builder.environment().put("MYSQL_PWD", password);
      }
      process = builder.start();
      if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
        process.destroyForcibly();
        throw new IllegalStateException("MySQL command exceeded its time limit.");
      }
      if (process.exitValue() != 0) {
        throw new IllegalStateException("MYSQL_COMMAND_FAILED");
      }
      return output != null ? "" : decodeCapturedOutput(Files.readAllBytes(destination)).trim();
    } catch (InterruptedException exception) {
      if (process != null) {
        process.destroyForcibly();
      }
      Thread.currentThread().interrupt();
      throw new IllegalStateException("MySQL command was interrupted.", exception);
    } catch (IOException exception) {
      throw new IllegalStateException("Could not run MySQL command.", exception);
    }
  }

  static String decodeCapturedOutput(byte[] bytes) {
    return new String(bytes, StandardCharsets.UTF_8);
  }
}
