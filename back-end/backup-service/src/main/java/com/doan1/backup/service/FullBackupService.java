package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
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
  private final Clock clock;
  private final Path directory;

  FullBackupService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs,
      Clock clock) {
    this(stateStore, mysql, r2, objectMapper, state, logs, clock, Path.of("/var/lib/mysql"));
  }

  FullBackupService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs,
      Clock clock,
      Path directory) {
    this.directory = directory;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.state = state;
    this.logs = logs;
    this.clock = clock;
  }

  Map<String, Object> performFullBackup() {
    try (var workspace = BackupWorkspace.create(stateStore.workDir())) {
      r2.requireBackupBucket();
      logs.append(
          BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.INFO, "Bắt đầu Full Backup.");
      state.updateStatus(Map.of("operationPhase", "DUMPING"));
      String uuid = BinlogSource.identity(mysql, directory);
      String backupId =
          "doan1-full-"
              + DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                  .withZone(ZoneOffset.UTC)
                  .format(clock.instant());
      Path sqlPath = workspace.directory().resolve(backupId + ".sql");
      Path gzipPath = workspace.directory().resolve(backupId + ".sql.gz");
      var before = DrillEvidence.beforeDump(mysql);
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

      BackupService.BackupMetadata metadata =
          new BackupService.BackupMetadata(
              1,
              backupId,
              clock.instant().toString(),
              BackupService.sha256(gzipPath),
              Files.size(gzipPath),
              BackupService.DATABASES,
              start.file(),
              start.position());
      Path metadataPath = workspace.directory().resolve(backupId + ".json");
      var verification = DrillEvidence.capture(mysql, metadata, before);
      byte[] report = objectMapper.writeValueAsBytes(verification);
      if (!DrillEvidence.CONTENT.equals(verification.scope())) {
        logs.append(
            BackupLogBuffer.Source.BACKUP,
            BackupLogBuffer.Level.WARN,
            "Chưa chứng minh được dữ liệu cùng mốc snapshot. Chỉ kiểm tra danh mục khi diễn tập.");
      }
      Path shaPath = workspace.directory().resolve(backupId + ".sha256");
      objectMapper.writerWithDefaultPrettyPrinter().writeValue(metadataPath.toFile(), metadata);
      Files.writeString(
          shaPath,
          metadata.sha256() + "  " + gzipPath.getFileName() + "\n",
          StandardCharsets.UTF_8);

      state.updateStatus(Map.of("operationPhase", "UPLOADING_FULL"));
      try (S3Client client = r2.openClient(false)) {
        var source = BinlogSource.read(mysql, directory);
        if (!source.uuid().equals(uuid))
          throw new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
        ArchiveGuard.open(r2, client, source, objectMapper, clock.instant());
        Map<String, String> headers = Map.of(ArchiveGuard.SOURCE, uuid);
        String fullKey = "full/" + gzipPath.getFileName();
        String metadataKey = "metadata/" + metadataPath.getFileName();
        String shaKey = "metadata/" + backupId + ".sha256";
        r2.upload(client, fullKey, gzipPath, "application/gzip", headers);
        r2.upload(client, shaKey, shaPath, "text/plain", headers);
        verifyUploadedObject(client, fullKey, Files.size(gzipPath), uuid);
        verifyUploadedObject(client, shaKey, Files.size(shaPath), uuid);
        String reportKey = DrillEvidence.key(backupId);
        r2.uploadBytes(client, reportKey, report, "application/json", headers);
        verifyUploadedObject(client, reportKey, report.length, uuid);
        r2.upload(client, metadataKey, metadataPath, "application/json", headers);
        verifyUploadedObject(client, metadataKey, Files.size(metadataPath), uuid);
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
      logs.append(
          BackupLogBuffer.Source.BACKUP,
          BackupLogBuffer.Level.FAIL,
          "Full Backup thất bại: " + BackupService.message(exception));
      throw BackupService.propagate("Full backup failed.", exception);
    }
  }

  private void verifyUploadedObject(S3Client client, String key, long expectedSize, String uuid) {
    var head = r2.head(client, key);
    if (!uuid.equals(head.metadata().get(ArchiveGuard.SOURCE)))
      throw new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
    if (head.contentLength() == null || head.contentLength() != expectedSize) {
      throw new IllegalStateException("Upload object không đầy đủ: " + key);
    }
  }
}
