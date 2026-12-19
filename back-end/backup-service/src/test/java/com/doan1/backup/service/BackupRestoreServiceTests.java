package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.services.s3.S3Client;

class BackupRestoreServiceTests {
  private static final String BACKUP_ID = "doan1-full-20261209T120000Z";

  @TempDir Path tempDir;

  private R2Storage r2;
  private BackupRestoreService restores;

  @BeforeEach
  void setUp() {
    BackupProperties properties =
        new BackupProperties(
            tempDir,
            new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
            new BackupProperties.Recovery("mysql-recovery", 3306, "recovery-password"),
            new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
            new BackupProperties.Schedule(86400, 60));
    BackupStateStore stateStore = mock(BackupStateStore.class);
    when(stateStore.workDir()).thenReturn(tempDir);
    r2 = mock(R2Storage.class);
    restores =
        new BackupRestoreService(
            properties,
            stateStore,
            mock(MysqlClient.class),
            r2,
            new ObjectMapper(),
            mock(BinlogArchiveService.class),
            new BackupStateOperations(stateStore));
  }

  @Test
  void performRestoreRejectsTargetBeforeFullBackup() throws Exception {
    S3Client client = mock(S3Client.class);
    when(r2.openClient(anyBoolean())).thenReturn(client);

    Path archive = tempDir.resolve("archive.sql.gz");
    try (GZIPOutputStream output = new GZIPOutputStream(Files.newOutputStream(archive))) {
      output.write("SELECT 1;\n".getBytes(StandardCharsets.UTF_8));
    }
    String sha256 = BackupService.sha256(archive);
    String metadata =
        """
        {
          "schemaVersion": 1,
          "backupId": "%s",
          "createdAt": "2026-12-09T12:00:00Z",
          "sha256": "%s",
          "sizeBytes": 12,
          "databases": ["doan1_identity"],
          "binlogStartFile": "doan1-bin.000001",
          "binlogStartPosition": 4
        }
        """
            .formatted(BACKUP_ID, sha256);

    doAnswer(
            invocation -> {
              String key = invocation.getArgument(1);
              Path destination = invocation.getArgument(2);
              Files.writeString(
                  destination, key.startsWith("metadata/") ? metadata : "SELECT 1;\n");
              if (key.startsWith("full/")) {
                Files.copy(archive, destination);
              }
              return null;
            })
        .when(r2)
        .download(eq(client), any(), any(Path.class));

    assertThrows(
        RuntimeException.class, () -> restores.performRestore(BACKUP_ID, "2026-12-09T11:59:00Z"));
  }

  @Test
  void drillDownloadRejectsSha256Mismatch() throws Exception {
    S3Client client = mock(S3Client.class);
    when(r2.openClient(anyBoolean())).thenReturn(client);

    String metadata =
        """
        {
          "schemaVersion": 1,
          "backupId": "%s",
          "createdAt": "2026-12-09T12:00:00Z",
          "sha256": "%s",
          "sizeBytes": 12,
          "databases": ["doan1_identity"],
          "binlogStartFile": "doan1-bin.000001",
          "binlogStartPosition": 4
        }
        """
            .formatted(BACKUP_ID, "0".repeat(64));

    doAnswer(
            invocation -> {
              String key = invocation.getArgument(1);
              Path destination = invocation.getArgument(2);
              if (key.startsWith("metadata/")) {
                Files.writeString(destination, metadata);
              } else {
                Files.writeString(destination, "wrong archive");
              }
              return null;
            })
        .when(r2)
        .download(eq(client), any(), any(Path.class));

    RuntimeException failure =
        assertThrows(RuntimeException.class, () -> restores.downloadFullBackup(BACKUP_ID));
    assertTrue(failure.getMessage().contains("SHA256"));
  }
}
