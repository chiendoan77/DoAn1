package com.doan1.backup.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Hold the recovery lock on the same non-reconnecting session that replaces the schemas. */
final class RecoverySession implements AutoCloseable {
  private final Process child;
  private final BufferedReader output;
  private final OutputStream input;
  private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();

  RecoverySession(ProcessBuilder command) throws IOException {
    child = command.redirectError(ProcessBuilder.Redirect.DISCARD).start();
    output = child.inputReader(StandardCharsets.UTF_8);
    input = child.getOutputStream();
    var timeout =
        timer.schedule(
            () -> {
              child.destroyForcibly();
            },
            15,
            TimeUnit.SECONDS);
    try {
      check("SELECT GET_LOCK('doan1_recovery',0),@@server_id,@@GLOBAL.read_only;", "1\t2\t0");
      timeout.cancel(false);
      timer.schedule(
          () -> {
            child.destroyForcibly();
          },
          2,
          TimeUnit.HOURS);
    } catch (IOException | RuntimeException failure) {
      close();
      throw failure;
    }
  }

  private void check(String sql, String expected) throws IOException {
    input.write((sql + "\n").getBytes(StandardCharsets.UTF_8));
    input.flush();
    if (!expected.equals(output.readLine()))
      throw new IllegalStateException("RECOVERY_NOT_AVAILABLE");
  }

  void replace(Path sql) throws IOException {
    importSql(sql);
    check("\nSELECT IS_USED_LOCK('doan1_recovery')=CONNECTION_ID();", "1");
  }

  void replaceWithReplay(Path sql) throws IOException {
    importSql(sql);
    // mysqlbinlog may set pseudo_thread_id. Only the session owning this lock can release it.
    check("\nSELECT RELEASE_LOCK('doan1_recovery'),@@server_id,@@GLOBAL.read_only;", "1\t2\t0");
  }

  private void importSql(Path sql) throws IOException {
    check(
        "SELECT IS_USED_LOCK('doan1_recovery')=CONNECTION_ID(),@@server_id,@@GLOBAL.read_only;",
        "1\t2\t0");
    for (String schema : BackupService.DATABASES)
      input.write(
          ("DROP DATABASE IF EXISTS `" + schema + "`;\n").getBytes(StandardCharsets.US_ASCII));
    Files.copy(sql, input);
  }

  void verifyTarget(String uuid) throws IOException {
    check("SELECT IS_USED_LOCK('doan1_recovery')=CONNECTION_ID(),@@server_uuid;", "1\t" + uuid);
  }

  @Override
  public void close() {
    timer.shutdownNow();
    child.destroyForcibly();
    try {
      input.close();
    } catch (IOException ignored) {
    }
    try {
      output.close();
    } catch (IOException ignored) {
    }
  }
}
