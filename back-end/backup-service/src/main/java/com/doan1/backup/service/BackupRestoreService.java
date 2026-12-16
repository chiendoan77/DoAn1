package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

final class BackupRestoreService {
  private final BackupProperties properties;
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final BinlogArchiveService binlogs;
  private final BackupStateOperations state;

  BackupRestoreService(
      BackupProperties properties,
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BinlogArchiveService binlogs,
      BackupStateOperations state) {
    this.properties = properties;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.binlogs = binlogs;
    this.state = state;
  }

  Map<String, Object> performRestore(String backupId, String targetTime) {
    Path sqlPath = stateStore.workDir().resolve(backupId + "-restore.sql");
    Path replayPath = stateStore.workDir().resolve(backupId + "-replay.sql");
    try {
      OffsetDateTime target = BackupService.parseOffsetDateTime(targetTime);
      state.updateStatus(Map.of("operationPhase", "DOWNLOADING_BACKUP"));
      BackupDownload backup = downloadFullBackup(backupId);
      OffsetDateTime createdAt = BackupService.parseOffsetDateTime(backup.metadata().createdAt());
      if (target.isBefore(createdAt)) {
        throw new IllegalArgumentException(
            "Thời điểm PITR phải bằng hoặc sau thời điểm Full Backup.");
      }
      String targetUtc =
          target
              .withOffsetSameInstant(ZoneOffset.UTC)
              .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

      state.updateStatus(Map.of("operationPhase", "VERIFYING_BACKUP"));
      try (InputStream input =
              new java.util.zip.GZIPInputStream(Files.newInputStream(backup.archive()));
          OutputStream output = Files.newOutputStream(sqlPath)) {
        input.transferTo(output);
      }

      List<BackupService.BackupBinlog> binlogEntries;
      Map<String, Object> result = new LinkedHashMap<>();
      try (S3Client client = r2.openClient(true)) {
        state.updateStatus(Map.of("operationPhase", "VERIFYING_BINLOGS"));
        binlogEntries = binlogs.listBinlogObjects(client);
        if (binlogEntries.isEmpty()) {
          throw new IllegalStateException("Không có Binlog đã archive để phục hồi.");
        }
        OffsetDateTime latestArchiveTime =
            BackupService.parseOffsetDateTime(
                binlogEntries.get(binlogEntries.size() - 1).lastModified());
        if (target.isAfter(latestArchiveTime)) {
          throw new IllegalArgumentException(
              "Thời điểm cần khôi phục vượt quá dữ liệu Binlog đã archive.");
        }

        List<String> names = binlogEntries.stream().map(BackupService.BackupBinlog::file).toList();
        int startIndex = names.indexOf(backup.metadata().binlogStartFile());
        if (startIndex < 0) {
          throw new IllegalStateException(
              "Thiếu binlog bắt đầu: " + backup.metadata().binlogStartFile());
        }
        List<BackupService.BackupBinlog> relevant = binlogEntries.subList(startIndex, names.size());
        List<String> gaps =
            BackupService.missingBinlogRanges(
                relevant.stream().map(BackupService.BackupBinlog::file).toList());
        if (!gaps.isEmpty()) {
          throw new IllegalStateException("Thiếu Binlog sequence: " + String.join(", ", gaps));
        }

        Map<String, String> checksums = new HashMap<>();
        relevant.forEach(item -> checksums.put(item.file(), item.sha256()));
        List<Path> downloaded = new ArrayList<>();
        for (BackupService.BackupBinlog item : relevant) {
          Path path = stateStore.workDir().resolve(item.file());
          r2.download(client, "binlogs/" + item.file(), path);
          if (!BackupService.sha256(path).equals(checksums.get(item.file()))) {
            throw new IllegalStateException("SHA256 Binlog không khớp: " + item.file());
          }
          downloaded.add(path);
        }
        if (downloaded.isEmpty()) {
          throw new IllegalStateException("Không tìm thấy binlog cần thiết.");
        }

        state.updateStatus(Map.of("operationPhase", "PREPARING_RECOVERY"));
        String resetSql =
            BackupService.DATABASES.stream()
                    .map(database -> "DROP DATABASE IF EXISTS `" + database + "`")
                    .collect(java.util.stream.Collectors.joining("; "))
                + ";";
        mysql.resetRecoveryDatabases(resetSql);
        state.updateStatus(Map.of("operationPhase", "IMPORTING_FULL_BACKUP"));
        mysql.importRecoverySql(sqlPath);

        state.updateStatus(Map.of("operationPhase", "REPLAYING_BINLOGS"));
        mysql.replayBinlogs(
            targetUtc, backup.metadata().binlogStartPosition(), downloaded, replayPath);
        mysql.applyRecoveryReplay(replayPath);
        result.put("backupId", backupId);
        result.put("targetTime", targetTime);
        result.put("recoveryHost", properties.recovery().mysqlHost());
        result.put(
            "binlogFilesConsidered",
            downloaded.stream().map(path -> path.getFileName().toString()).toList());
      }
      state.updateStatus(BackupService.fields("lastRestore", result, "lastRestoreError", null));
      return result;
    } catch (Exception exception) {
      throw BackupService.propagate("PITR restore failed.", exception);
    } finally {
      BackupService.deleteAfterFailure(sqlPath);
      BackupService.deleteAfterFailure(replayPath);
    }
  }

  Map<String, Object> promoteRecoverySchemaToPrimary(
      String database, Map<?, ?> preview, String backupId, String targetTime) {
    String suffix = UUID.randomUUID().toString();
    Path replacementPath = stateStore.workDir().resolve("primary-restore-" + suffix + ".sql");
    Path rollbackPath = stateStore.workDir().resolve("primary-rollback-" + suffix + ".sql");
    boolean primarySchemaTouched = false;
    boolean primarySchemaExisted = false;
    boolean preserveRollback = false;
    try {
      MysqlClient.SchemaSnapshot primaryBefore = mysql.primarySchemaSnapshot(database);
      MysqlClient.SchemaSnapshot recovery = mysql.recoverySchemaSnapshot(database);
      verifyPreviewCounts(preview, primaryBefore, recovery);
      if (!recovery.exists()) {
        throw new IllegalStateException("Schema đích không tồn tại trên recovery instance.");
      }

      state.updateStatus(Map.of("operationPhase", "PREPARING_PRIMARY_SCHEMA"));
      mysql.dumpRecoveryDatabase(database, replacementPath);
      if (Files.size(replacementPath) == 0) {
        throw new IllegalStateException("Dump schema recovery bị rỗng.");
      }
      primarySchemaExisted = primaryBefore.exists();
      if (primarySchemaExisted) {
        mysql.dumpPrimaryRestoreDatabase(database, rollbackPath);
        if (Files.size(rollbackPath) == 0) {
          throw new IllegalStateException("Dump rollback schema MySQL chính bị rỗng.");
        }
      }

      state.updateStatus(Map.of("operationPhase", "RESTORING_PRIMARY_SCHEMA"));
      primarySchemaTouched = true;
      mysql.executePrimaryRestoreSql("DROP DATABASE IF EXISTS `" + database + "`");
      mysql.executePrimaryRestoreSql(
          "CREATE DATABASE `"
              + database
              + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
      mysql.replacePrimaryDatabase(database, replacementPath);

      MysqlClient.SchemaSnapshot restored = mysql.primarySchemaSnapshot(database);
      if (!recovery.tableRowCounts().equals(restored.tableRowCounts())) {
        throw new IllegalStateException("Số dòng sau restore không khớp với recovery.");
      }
      primarySchemaTouched = false;

      Map<String, Object> result = new LinkedHashMap<>();
      result.put("database", database);
      result.put("backupId", backupId);
      result.put("targetTime", targetTime);
      result.put("primaryHost", properties.mysql().host());
      result.put("restoredTables", restored.tableRowCounts().size());
      result.put(
          "restoredRows",
          restored.tableRowCounts().values().stream().mapToLong(Long::longValue).sum());
      return result;
    } catch (Exception exception) {
      if (primarySchemaTouched) {
        try {
          mysql.executePrimaryRestoreSql("DROP DATABASE IF EXISTS `" + database + "`");
          if (primarySchemaExisted) {
            mysql.executePrimaryRestoreSql(
                "CREATE DATABASE `"
                    + database
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            mysql.replacePrimaryDatabase(database, rollbackPath);
          }
        } catch (RuntimeException rollbackFailure) {
          if (primarySchemaExisted) {
            preserveRollback = true;
          }
          IllegalStateException unrecovered =
              new IllegalStateException(
                  primarySchemaExisted
                      ? "Restore and automatic rollback failed. Local rollback dump retained as "
                          + rollbackPath.getFileName()
                          + "."
                      : "Restore failed and the primary schema could not be removed.",
                  exception);
          unrecovered.addSuppressed(rollbackFailure);
          throw unrecovered;
        }
      }
      throw BackupService.propagate("Could not restore schema to the primary MySQL instance.", exception);
    } finally {
      BackupService.deleteAfterFailure(replacementPath);
      if (!preserveRollback) {
        BackupService.deleteAfterFailure(rollbackPath);
      }
    }
  }

  private void verifyPreviewCounts(
      Map<?, ?> preview,
      MysqlClient.SchemaSnapshot primary,
      MysqlClient.SchemaSnapshot recovery) {
    if (!primary.tableRowCounts().equals(previewRowCounts(preview, "primaryTableRowCounts"))
        || !recovery.tableRowCounts().equals(previewRowCounts(preview, "recoveryTableRowCounts"))) {
      throw new IllegalStateException(
          "Dữ liệu đã thay đổi sau khi xem trước. Hãy tạo preview mới trước khi restore.");
    }
  }

  private Map<String, Long> previewRowCounts(Map<?, ?> preview, String countField) {
    Object countsValue = preview.get(countField);
    if (!(countsValue instanceof Map<?, ?> counts)) {
      throw new IllegalStateException("Preview restore không hợp lệ.");
    }
    Map<String, Long> rowCounts = new LinkedHashMap<>();
    for (Map.Entry<?, ?> entry : counts.entrySet()) {
      if (!(entry.getKey() instanceof String tableName)
          || !(entry.getValue() instanceof Number rowCount)) {
        throw new IllegalStateException("Preview restore không hợp lệ.");
      }
      rowCounts.put(tableName, rowCount.longValue());
    }
    return rowCounts;
  }

  private BackupDownload downloadFullBackup(String backupId) {
    if (!BackupService.BACKUP_ID.matcher(backupId).matches()) {
      throw new IllegalArgumentException("Mã backup không hợp lệ.");
    }
    Path metadataPath = stateStore.workDir().resolve(backupId + ".json");
    Path archivePath = stateStore.workDir().resolve(backupId + ".sql.gz");
    try (S3Client client = r2.openClient(true)) {
      r2.download(client, "metadata/" + backupId + ".json", metadataPath);
      BackupService.BackupMetadata metadata =
          objectMapper.readValue(metadataPath.toFile(), BackupService.BackupMetadata.class);
      if (!backupId.equals(metadata.backupId())
          || metadata.sha256() == null
          || !metadata.sha256().matches("[a-fA-F0-9]{64}")
          || metadata.binlogStartPosition() < 4
          || metadata.binlogStartFile() == null
          || !BackupService.BINLOG_NAME.matcher(metadata.binlogStartFile()).matches()) {
        throw new IllegalStateException("Metadata full backup không hợp lệ.");
      }
      r2.download(client, "full/" + backupId + ".sql.gz", archivePath);
      if (!BackupService.sha256(archivePath).equalsIgnoreCase(metadata.sha256())) {
        throw new IllegalStateException("SHA256 full backup không khớp.");
      }
      return new BackupDownload(metadata, archivePath);
    } catch (IOException | S3Exception exception) {
      throw new IllegalStateException("Could not download the full backup.", exception);
    }
  }

  private record BackupDownload(BackupService.BackupMetadata metadata, Path archive) {}
}
