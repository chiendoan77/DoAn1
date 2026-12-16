package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupRestoreServiceTests {
  private static final String DATABASE = "doan1_booking";

  @TempDir Path tempDir;

  private MysqlClient mysql;
  private BackupRestoreService restores;

  @BeforeEach
  void setUp() {
    BackupProperties properties =
        new BackupProperties(
            tempDir,
            new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
            new BackupProperties.MysqlRestore("restore", "restore-password"),
            new BackupProperties.Recovery("mysql-recovery", 3306, "recovery-password"),
            new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
            new BackupProperties.Schedule(86400, 60));
    BackupStateStore stateStore = mock(BackupStateStore.class);
    when(stateStore.workDir()).thenReturn(tempDir);
    mysql = mock(MysqlClient.class);
    restores =
        new BackupRestoreService(
            properties,
            stateStore,
            mysql,
            mock(R2Storage.class),
            new ObjectMapper(),
            mock(BinlogArchiveService.class),
            new BackupStateOperations(stateStore));
  }

  @Test
  void refusesPrimaryRestoreWhenPreviewCountsAreStale() {
    when(mysql.primarySchemaSnapshot(DATABASE))
        .thenReturn(new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 4L)));
    when(mysql.recoverySchemaSnapshot(DATABASE))
        .thenReturn(new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 3L)));

    assertThrows(
        IllegalStateException.class,
        () ->
            restores.promoteRecoverySchemaToPrimary(
                DATABASE, preview(Map.of("bookings", 2L)), "backup-id", "2026-12-09T12:30:00Z"));

    verify(mysql, never()).dumpRecoveryDatabase(eq(DATABASE), any(Path.class));
    verify(mysql, never()).executePrimaryRestoreSql(any());
  }

  @Test
  void replacesOnlyTheSelectedSchemaAndKeepsRollbackWhenImportFails() throws Exception {
    when(mysql.primarySchemaSnapshot(DATABASE))
        .thenReturn(
            new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 4L)),
            new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 3L)));
    when(mysql.recoverySchemaSnapshot(DATABASE))
        .thenReturn(new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 3L)));
    writeDumpOnCall(mysql, true);
    writeDumpOnCall(mysql, false);
    doThrow(new IllegalStateException("primary import failed"))
        .doNothing()
        .when(mysql)
        .replacePrimaryDatabase(eq(DATABASE), any(Path.class));

    assertThrows(
        IllegalStateException.class,
        () ->
            restores.promoteRecoverySchemaToPrimary(
                DATABASE, preview(Map.of("bookings", 4L)), "backup-id", "2026-12-09T12:30:00Z"));

    verify(mysql, org.mockito.Mockito.times(2))
        .executePrimaryRestoreSql("DROP DATABASE IF EXISTS `" + DATABASE + "`");
    verify(mysql, org.mockito.Mockito.times(2))
        .executePrimaryRestoreSql(
            "CREATE DATABASE `" + DATABASE + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
    verify(mysql, org.mockito.Mockito.times(2))
        .replacePrimaryDatabase(eq(DATABASE), any(Path.class));
  }

  @Test
  void restoresOnlyTheSelectedSchemaWhenPrimaryImportSucceeds() throws Exception {
    when(mysql.primarySchemaSnapshot(DATABASE))
        .thenReturn(
            new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 4L)),
            new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 3L)));
    when(mysql.recoverySchemaSnapshot(DATABASE))
        .thenReturn(new MysqlClient.SchemaSnapshot(true, Map.of("bookings", 3L)));
    writeDumpOnCall(mysql, true);
    writeDumpOnCall(mysql, false);

    Map<String, Object> result =
        restores.promoteRecoverySchemaToPrimary(
            DATABASE, preview(Map.of("bookings", 4L)), "backup-id", "2026-12-09T12:30:00Z");

    assertEquals(DATABASE, result.get("database"));
    assertEquals(3L, result.get("restoredRows"));
    verify(mysql)
        .executePrimaryRestoreSql(
            "DROP DATABASE IF EXISTS `" + DATABASE + "`");
    verify(mysql)
        .replacePrimaryDatabase(eq(DATABASE), any(Path.class));
  }

  private Map<String, Object> preview(Map<String, Long> primaryRows) {
    return Map.of(
        "primaryTableRowCounts", primaryRows,
        "recoveryTableRowCounts", Map.of("bookings", 3L));
  }

  private void writeDumpOnCall(MysqlClient client, boolean recoveryDump) throws IOException {
    if (recoveryDump) {
      doAnswer(
              invocation -> {
                Files.writeString(invocation.getArgument(1), "recovery dump");
                return null;
              })
          .when(client)
          .dumpRecoveryDatabase(eq(DATABASE), any(Path.class));
      return;
    }
    doAnswer(
            invocation -> {
              Files.writeString(invocation.getArgument(1), "primary rollback dump");
              return null;
            })
        .when(client)
        .dumpPrimaryRestoreDatabase(eq(DATABASE), any(Path.class));
  }
}
