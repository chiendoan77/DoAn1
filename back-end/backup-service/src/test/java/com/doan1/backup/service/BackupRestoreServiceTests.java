package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
  private final MysqlClient mysql = mock(MysqlClient.class);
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
            mysql,
            r2,
            new ObjectMapper(),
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
          "sizeBytes": %d,
          "databases": ["doan1_identity"],
          "binlogStartFile": "doan1-bin.000001",
          "binlogStartPosition": 4
        }
        """
            .formatted(BACKUP_ID, sha256, Files.size(archive));

    doAnswer(
            invocation -> {
              String key = invocation.getArgument(1);
              Path destination = invocation.getArgument(2);
              if (key.equals("metadata/" + BACKUP_ID + ".json")) {
                Files.writeString(destination, metadata);
              } else {
                assertEquals("full/" + BACKUP_ID + ".sql.gz", key);
                Files.copy(archive, destination);
              }
              return null;
            })
        .when(r2)
        .download(eq(client), any(), any(Path.class));

    var failure =
        assertThrows(
            IllegalArgumentException.class,
            () -> restores.performRestore(BACKUP_ID, "2026-12-09T11:59:00Z"));
    assertEquals("Thời điểm PITR phải bằng hoặc sau thời điểm Full Backup.", failure.getMessage());
    try (var paths = Files.list(tempDir)) {
      assertEquals(java.util.List.of(archive), paths.toList());
    }
    verifyNoInteractions(mysql);
  }

  @Test
  void recentUploadDoesNotProveAPitrTimeBeyondTheLastCommit() throws Exception {
    S3Client client = mock(S3Client.class);
    when(r2.openClient(true)).thenReturn(client);
    var id = "doan1-full-20261226T194557Z";
    var file = "doan1-bin.000004";
    Path archive = tempDir.resolve("fixture.sql.gz");
    try (var output = new GZIPOutputStream(Files.newOutputStream(archive))) {
      output.write(
          ("-- CHANGE REPLICATION SOURCE TO SOURCE_LOG_FILE='" + file + "', SOURCE_LOG_POS=375;\n")
              .getBytes(StandardCharsets.UTF_8));
    }
    var metadata =
        new BackupService.BackupMetadata(
            1,
            id,
            "2026-12-26T19:45:57.600Z",
            BackupService.sha256(archive),
            Files.size(archive),
            BackupService.DATABASES,
            file,
            375);
    Path binlog = tempDir.resolve(file);
    try (var fixture = getClass().getResourceAsStream("/recovery/" + file + ".b64")) {
      Files.write(binlog, java.util.Base64.getMimeDecoder().decode(fixture.readAllBytes()));
    }
    var recent =
        software.amazon.awssdk.services.s3.model.HeadObjectResponse.builder()
            .lastModified(java.time.Instant.parse("2026-12-27T01:00:00Z"))
            .contentLength(Files.size(binlog))
            .metadata(java.util.Map.of("sha256", BackupService.sha256(binlog)))
            .build();
    when(r2.head(client, "full/" + id + ".sql.gz")).thenReturn(recent);
    when(r2.head(client, "binlogs/" + file)).thenReturn(recent);
    when(r2.head(client, "binlogs/doan1-bin.000005"))
        .thenThrow(
            software.amazon.awssdk.services.s3.model.S3Exception.builder().statusCode(404).build());
    doAnswer(
            call -> {
              String key = call.getArgument(1);
              Path dest = call.getArgument(2);
              if (key.startsWith("metadata/"))
                new ObjectMapper().writeValue(dest.toFile(), metadata);
              else Files.copy(key.startsWith("binlogs/") ? binlog : archive, dest);
              return null;
            })
        .when(r2)
        .download(eq(client), any(), any());
    var error =
        assertThrows(
            IllegalStateException.class, () -> restores.performRestore(id, "2026-12-26T20:00:00Z"));
    assertTrue(error.getMessage().contains("BINLOG_GAP_OR_UNPROVEN_TARGET"));
    verifyNoInteractions(mysql);
    try (var files = Files.list(tempDir)) {
      assertEquals(
          java.util.Set.of(archive, binlog), files.collect(java.util.stream.Collectors.toSet()));
    }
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
        assertThrows(RuntimeException.class, () -> restores.downloadFullBackup(BACKUP_ID, tempDir));
    assertTrue(failure.getMessage().contains("SHA256"));
  }
}
