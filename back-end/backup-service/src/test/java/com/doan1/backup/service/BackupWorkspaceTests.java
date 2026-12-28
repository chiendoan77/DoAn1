package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupWorkspaceTests {
  @TempDir Path state;

  @Test
  void cleanupRecoversInterruptedTaskButRespectsInvestigationHoldAndUnknownFiles()
      throws Exception {
    Path work = Files.createDirectory(state.resolve("work"));
    Path hold = Files.createFile(state.resolve("recovery-investigation.lock"));
    Path unknown =
        Files.writeString(Files.createDirectory(work.resolve("job-123")).resolve("note"), "keep");
    Path audit = Files.writeString(state.resolve("audit.jsonl"), "evidence");
    Path interrupted = BackupWorkspace.create(work).directory();
    Files.writeString(interrupted.resolve("restore.sql"), "sensitive");
    Files.writeString(interrupted.resolve("doan1-bin.000001"), "sensitive");
    BackupWorkspace.cleanAbandoned(work);
    assertTrue(Files.exists(interrupted));
    Files.delete(hold);
    BackupWorkspace.cleanAbandoned(work);
    assertFalse(Files.exists(interrupted));
    assertEquals("keep", Files.readString(unknown));
    assertEquals("evidence", Files.readString(audit));
  }

  @Test
  void privatePermissionsOnPosixFileSystem() throws Exception {
    // Exercise the POSIX branch even on Windows, using the JDK's built-in POSIX zip provider.
    try (var fs =
        FileSystems.newFileSystem(
            state.resolve("attributes.zip"),
            Map.of("create", "true", "enablePosixFileAttributes", "true"))) {
      Path work = fs.getPath("/work");
      BackupWorkspace.privateDirectory(work);
      var expected = PosixFilePermissions.fromString("rwx------");
      assertEquals(expected, Files.getPosixFilePermissions(work));
      try (var job = BackupWorkspace.create(work)) {
        assertEquals(expected, Files.getPosixFilePermissions(job.directory()));
        Files.writeString(job.directory().resolve("drill.sql"), "private");
      }
      try (var paths = Files.list(work)) {
        assertEquals(0, paths.count());
      }
    }
  }

  @Test
  void databaseChildrenOnlyReceiveRequiredEnvironmentAndDiscardDiagnostics() {
    var command = MysqlClient.isolatedCommand(List.of("mysql"));
    assertEquals(ProcessBuilder.Redirect.DISCARD, command.redirectError());
    assertEquals("UTC", command.environment().get("TZ"));
    assertTrue(
        command.environment().keySet().stream()
            .allMatch(name -> name.matches("(?i)PATH|SystemRoot|TZ")));
  }

  @Test
  void fullBackupFailureRemovesPartialDumpAndHidesRawMysqlDetails() throws Exception {
    String uuid = "10000000-1234-4321-9876-100000000000";
    Files.writeString(state.resolve("auto.cnf"), "server-uuid=" + uuid);
    Path work = Files.createDirectory(state.resolve("work"));
    var store = mock(BackupStateStore.class);
    when(store.workDir()).thenReturn(work);
    var mysql = mock(MysqlClient.class);
    when(mysql.query("SELECT @@server_uuid")).thenReturn(uuid);
    var clock = java.time.Clock.systemUTC();
    var logs = new BackupLogBuffer(clock);
    String details = "private@example.test 0987654321 raw SQL";
    doAnswer(
            call -> {
              Files.writeString(call.getArgument(0, Path.class), details);
              throw new IllegalStateException(details);
            })
        .when(mysql)
        .dump(any());
    var full =
        new FullBackupService(
            store,
            mysql,
            mock(R2Storage.class),
            new com.fasterxml.jackson.databind.ObjectMapper(),
            new BackupStateOperations(store),
            logs,
            clock,
            state);
    assertThrows(IllegalStateException.class, full::performFullBackup);
    verify(mysql).dump(any());
    try (var files = Files.list(work)) {
      assertEquals(0, files.count());
    }
    String result = logs.entriesAfter(0).toString();
    assertFalse(result.contains("private@example.test"));
    assertTrue(result.contains("BACKUP_FAILED"));
  }
}
