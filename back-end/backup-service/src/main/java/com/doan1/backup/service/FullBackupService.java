package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import software.amazon.awssdk.services.s3.S3Client;

final class FullBackupService {
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final BackupStateOperations state;
  private final BackupLogBuffer logs;

  FullBackupService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state) {
    this(stateStore, mysql, r2, objectMapper, state, new BackupLogBuffer());
  }

  FullBackupService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs) {
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.state = state;
    this.logs = logs;
  }

  Map<String, Object> performFullBackup() {
    Path sqlPath = null;
    try {
      logs.append(
          BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.INFO, "Bắt đầu Full Backup.");
      state.updateStatus(Map.of("operationPhase", "DUMPING"));
      String backupId =
          "doan1-full-"
              + DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                  .withZone(ZoneOffset.UTC)
                  .format(Instant.now());
      sqlPath = stateStore.workDir().resolve(backupId + ".sql");
      Path gzipPath = stateStore.workDir().resolve(backupId + ".sql.gz");
      mysql.dump(sqlPath);
      byte[] header;
      try (InputStream input = Files.newInputStream(sqlPath)) {
        header = input.readNBytes(512 * 1024);
      }
      BackupService.BinlogStart start = BackupService.extractBinlogStart(header);
      if (start == null) {
        throw new IllegalStateException(
            "Could not read the snapshot binlog position from mysqldump.");
      }

      state.updateStatus(Map.of("operationPhase", "COMPRESSING"));
      try (InputStream input = Files.newInputStream(sqlPath);
          OutputStream output =
              new java.util.zip.GZIPOutputStream(Files.newOutputStream(gzipPath))) {
        input.transferTo(output);
      }
      Files.deleteIfExists(sqlPath);
      sqlPath = null;

      BackupService.BackupMetadata metadata =
          new BackupService.BackupMetadata(
              1,
              backupId,
              Instant.now().toString(),
              BackupService.sha256(gzipPath),
              Files.size(gzipPath),
              BackupService.DATABASES,
              start.file(),
              start.position());
      Path metadataPath = stateStore.workDir().resolve(backupId + ".json");
      Path shaPath = stateStore.workDir().resolve(backupId + ".sha256");
      objectMapper.writerWithDefaultPrettyPrinter().writeValue(metadataPath.toFile(), metadata);
      Files.writeString(
          shaPath,
          metadata.sha256() + "  " + gzipPath.getFileName() + "\n",
          StandardCharsets.UTF_8);

      state.updateStatus(Map.of("operationPhase", "UPLOADING_FULL"));
      try (S3Client client = r2.openClient(false)) {
        String fullKey = "full/" + gzipPath.getFileName();
        String metadataKey = "metadata/" + metadataPath.getFileName();
        String shaKey = "metadata/" + backupId + ".sha256";
        r2.upload(client, fullKey, gzipPath, "application/gzip", Map.of());
        r2.upload(client, shaKey, shaPath, "text/plain", Map.of());
        verifyUploadedObject(client, fullKey, Files.size(gzipPath));
        verifyUploadedObject(client, shaKey, Files.size(shaPath));
        r2.upload(client, metadataKey, metadataPath, "application/json", Map.of());
        verifyUploadedObject(client, metadataKey, Files.size(metadataPath));
      }
      Map<String, Object> metadataMap = objectMapper.convertValue(metadata, BackupService.MAP_TYPE);
      state.audit(
          "worker",
          "full_backup",
          "success",
          Map.of("backupId", backupId, "sha256", metadata.sha256()));
      state.updateStatus(
          BackupService.fields(
              "lastFullBackup",
              metadataMap,
              "lastFullBackupError",
              null,
              "operationPhase",
              "COMPLETE"));
      logs.append(
          BackupLogBuffer.Source.BACKUP,
          BackupLogBuffer.Level.OK,
          "Full Backup hoàn tất: " + metadata.sizeBytes() + " bytes, SHA256 " + metadata.sha256());
      return metadataMap;
    } catch (Exception exception) {
      if (sqlPath != null) {
        BackupService.deleteAfterFailure(sqlPath);
      }
      logs.append(
          BackupLogBuffer.Source.BACKUP,
          BackupLogBuffer.Level.FAIL,
          "Full Backup thất bại: " + safeFailure(exception));
      throw BackupService.propagate("Full backup failed.", exception);
    }
  }

  private String safeFailure(Exception exception) {
    String message = exception.getMessage();
    if (message == null || message.isBlank()) {
      return exception.getClass().getSimpleName();
    }
    return message.replaceAll("[\\r\\n]+", " ");
  }

  private void verifyUploadedObject(S3Client client, String key, long expectedSize) {
    if (r2.head(client, key).contentLength() != expectedSize) {
      throw new IllegalStateException("Upload object không đầy đủ: " + key);
    }
  }
}
