package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class MysqlClient {
  private static final Logger LOGGER = LoggerFactory.getLogger(MysqlClient.class);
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

  public void dumpPrimaryRestoreDatabase(String database, Path output) {
    BackupProperties.Mysql mysql = properties.mysql();
    BackupProperties.MysqlRestore restore = properties.mysqlRestore();
    requireRestoreCredentials(restore);
    run(
        dumpCommand(mysql.host(), mysql.port(), restore.username(), database),
        restore.password(),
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

  public void replacePrimaryDatabase(String database, Path input) {
    BackupProperties.Mysql mysql = properties.mysql();
    BackupProperties.MysqlRestore restore = properties.mysqlRestore();
    requireRestoreCredentials(restore);
    List<String> command =
        new ArrayList<>(
            List.of(
                "mysql",
                "-h",
                mysql.host(),
                "-P",
                Integer.toString(mysql.port()),
                "-u",
                restore.username(),
                "-N",
                "-B",
                "-D",
                database));
    run(command, restore.password(), input, null, Duration.ofHours(2));
  }

  public void executePrimaryRestoreSql(String sql) {
    BackupProperties.Mysql mysql = properties.mysql();
    BackupProperties.MysqlRestore restore = properties.mysqlRestore();
    requireRestoreCredentials(restore);
    run(
        mysqlCommand(mysql.host(), mysql.port(), restore.username(), sql),
        restore.password(),
        null,
        null,
        Duration.ofSeconds(30));
  }

  private void requireRestoreCredentials(BackupProperties.MysqlRestore restore) {
    if (restore == null
        || restore.username() == null
        || restore.username().isBlank()
        || restore.password() == null
        || restore.password().isBlank()) {
      throw new IllegalStateException(
          "MYSQL_RESTORE_USERNAME and MYSQL_RESTORE_PASSWORD must be configured.");
    }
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

  public SchemaSnapshot primarySchemaSnapshot(String database) {
    BackupProperties.Mysql mysql = properties.mysql();
    return schemaSnapshot(mysql.host(), mysql.port(), mysql.username(), mysql.password(), database);
  }

  public SchemaSnapshot recoverySchemaSnapshot(String database) {
    BackupProperties.Recovery recovery = properties.recovery();
    return schemaSnapshot(
        recovery.mysqlHost(), recovery.mysqlPort(), "root", recovery.mysqlRootPassword(), database);
  }

  private SchemaSnapshot schemaSnapshot(
      String host, int port, String username, String password, String database) {
    String escapedDatabase = database.replace("'", "''");
    boolean exists =
        "1"
            .equals(
                run(
                        mysqlCommand(
                            host,
                            port,
                            username,
                            "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='"
                                + escapedDatabase
                                + "'"),
                        password,
                        null,
                        null,
                        Duration.ofSeconds(30))
                    .trim());
    if (!exists) {
      return new SchemaSnapshot(false, Map.of());
    }

    String tableQuery =
        "SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='"
            + escapedDatabase
            + "' AND TABLE_TYPE='BASE TABLE' ORDER BY TABLE_NAME";
    List<String> tables =
        run(
                mysqlCommand(host, port, username, tableQuery),
                password,
                null,
                null,
                Duration.ofSeconds(30))
            .lines()
            .filter(line -> !line.isBlank())
            .toList();
    if (tables.isEmpty()) {
      return new SchemaSnapshot(true, Map.of());
    }

    String countQuery =
        tables.stream()
            .map(
                table -> {
                  String escapedTable = table.replace("`", "``");
                  String escapedLabel = table.replace("'", "''");
                  return "SELECT '"
                      + escapedLabel
                      + "', COUNT(*) FROM `"
                      + database
                      + "`.`"
                      + escapedTable
                      + "`";
                })
            .collect(java.util.stream.Collectors.joining(" UNION ALL "));
    Map<String, Long> rowCounts = new LinkedHashMap<>();
    run(
            mysqlCommand(host, port, username, countQuery),
            password,
            null,
            null,
            Duration.ofMinutes(10))
        .lines()
        .filter(line -> !line.isBlank())
        .forEach(
            line -> {
              String[] columns = line.split("\\t", 2);
              if (columns.length != 2) {
                throw new IllegalStateException("Could not parse MySQL table row counts.");
              }
              rowCounts.put(columns[0], Long.parseLong(columns[1]));
            });
    return new SchemaSnapshot(true, rowCounts);
  }

  public void resetRecoveryDatabases(String sql) {
    BackupProperties.Recovery recovery = properties.recovery();
    run(
        mysqlCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", sql),
        recovery.mysqlRootPassword(),
        null,
        null,
        Duration.ofSeconds(30));
  }

  public void importRecoverySql(Path input) {
    BackupProperties.Recovery recovery = properties.recovery();
    run(
        mysqlCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", null),
        recovery.mysqlRootPassword(),
        input,
        null,
        Duration.ofHours(2));
  }

  public void replayBinlogs(String targetUtc, long startPosition, List<Path> binlogs, Path output) {
    List<String> command =
        new ArrayList<>(
            List.of(
                "mysqlbinlog",
                "--stop-datetime=" + targetUtc,
                "--start-position=" + startPosition));
    command.addAll(binlogs.stream().map(Path::toString).toList());
    run(command, null, null, output, Duration.ofMinutes(5));
  }

  public void applyRecoveryReplay(Path input) {
    BackupProperties.Recovery recovery = properties.recovery();
    run(
        mysqlCommand(recovery.mysqlHost(), recovery.mysqlPort(), "root", null),
        recovery.mysqlRootPassword(),
        input,
        null,
        Duration.ofMinutes(5));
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
    Path stderr = null;
    Path capturedOutput = null;
    Process process = null;
    try {
      stderr = Files.createTempFile(stateStore.workDir(), "backup-stderr-", ".log");
      if (output == null) {
        capturedOutput = Files.createTempFile(stateStore.workDir(), "backup-output-", ".tmp");
      } else {
        Files.createDirectories(output.getParent());
      }
      ProcessBuilder builder = new ProcessBuilder(command).redirectError(stderr.toFile());
      if (input != null) {
        builder.redirectInput(input.toFile());
      }
      if (output != null) {
        builder.redirectOutput(output.toFile());
      } else {
        builder.redirectOutput(capturedOutput.toFile());
      }
      if (password != null) {
        builder.environment().put("MYSQL_PWD", password);
      }
      process = builder.start();
      if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
        process.destroyForcibly();
        throw new IllegalStateException("MySQL command exceeded its time limit.");
      }
      String error = Files.readString(stderr, StandardCharsets.UTF_8).trim();
      if (process.exitValue() != 0) {
        throw new IllegalStateException(error.isEmpty() ? "MySQL command failed." : error);
      }
      return capturedOutput == null
          ? ""
          : Files.readString(capturedOutput, StandardCharsets.UTF_8).trim();
    } catch (InterruptedException exception) {
      if (process != null) {
        process.destroyForcibly();
      }
      Thread.currentThread().interrupt();
      throw new IllegalStateException("MySQL command was interrupted.", exception);
    } catch (IOException exception) {
      throw new IllegalStateException("Could not run MySQL command.", exception);
    } finally {
      deleteQuietly(stderr);
      deleteQuietly(capturedOutput);
    }
  }

  private void deleteQuietly(Path path) {
    if (path == null) {
      return;
    }
    try {
      Files.deleteIfExists(path);
    } catch (IOException exception) {
      LOGGER.warn(
          "Could not remove temporary MySQL command file {}", path.getFileName(), exception);
    }
  }

  public record SchemaSnapshot(boolean exists, Map<String, Long> tableRowCounts) {}
}
