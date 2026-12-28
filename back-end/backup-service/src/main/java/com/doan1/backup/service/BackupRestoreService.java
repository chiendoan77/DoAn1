package com.doan1.backup.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

final class BackupRestoreService {
  private final BackupProperties properties;
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final BackupStateOperations state;

  BackupRestoreService(
      BackupProperties properties,
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state) {
    this.properties = properties;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.state = state;
  }

  Map<String, Object> performRestore(String backupId, String targetTime) {
    try (var workspace = BackupWorkspace.create(stateStore.workDir())) {
      Path dir = workspace.directory();
      Path sqlPath = dir.resolve("restore.sql");
      OffsetDateTime target = BackupService.parseOffsetDateTime(targetTime);
      state.updateStatus(Map.of("operationPhase", "DOWNLOADING_BACKUP"));
      BackupDownload backup = downloadFullBackup(backupId, dir);
      OffsetDateTime createdAt = BackupService.parseOffsetDateTime(backup.metadata().createdAt());
      if (target.isBefore(createdAt)) {
        throw new IllegalArgumentException(
            "Thời điểm PITR phải bằng hoặc sau thời điểm Full Backup.");
      }
      state.updateStatus(Map.of("operationPhase", "VERIFYING_BACKUP"));
      unpack(backup.archive(), sqlPath);
      verifyDumpCoordinates(sqlPath, backup.metadata());
      Map<String, Object> result = new LinkedHashMap<>();
      try (S3Client client = r2.openClient(true)) {
        state.updateStatus(Map.of("operationPhase", "VERIFYING_BINLOGS"));
        String source =
            r2.head(client, "full/" + backupId + ".sql.gz").metadata().get(ArchiveGuard.SOURCE);
        var plan =
            BinlogReplayPlan.prepare(
                r2, client, sqlPath.getParent(), backup.metadata(), targetTime, source);
        MysqlClient.appendReplay(sqlPath, backup.metadata().binlogStartPosition(), plan);
        plan.requireCurrent(r2, client);
        state.updateStatus(Map.of("operationPhase", "PREPARING_RECOVERY"));
        confirmAvailable();
        try (RecoverySession session = mysql.reserveRecovery()) {
          state.updateStatus(Map.of("operationPhase", "IMPORTING_FULL_AND_REPLAY"));
          session.replaceWithReplay(sqlPath);
        }
        result.put("backupId", backupId);
        result.put("targetTime", targetTime);
        result.put("lastCommitUtc", plan.lastCommitUtc());
        result.put("recoveryHost", properties.recovery().mysqlHost());
        result.put(
            "binlogFilesConsidered",
            plan.archives().stream().map(BinlogReplayPlan.Archive::file).toList());
      }
      state.updateStatus(BackupService.fields("lastRestore", result, "lastRestoreError", null));
      return result;
    } catch (Exception exception) {
      throw BackupService.propagate("PITR restore failed.", exception);
    }
  }

  void confirmAvailable() {
    if (!Files.notExists(
        properties.stateDir().resolve("recovery-investigation.lock"), LinkOption.NOFOLLOW_LINKS))
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Recovery đang được giữ để điều tra.", ErrorCode.CONFLICT);
  }

  private DrillEvidence verification(
      BackupService.BackupMetadata metadata, List<String> tables, Path dir) throws IOException {
    String key = DrillEvidence.key(metadata.backupId());
    Path copy = dir.resolve("verification.json");
    try (S3Client client = r2.openClient(true)) {
      if (!r2.exists(client, key)) return null;
      r2.download(client, key, copy);
      DrillEvidence proof =
          objectMapper
              .readerFor(DrillEvidence.class)
              .with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
              .with(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
              .readValue(copy.toFile());
      proof.validate(metadata, tables);
      return proof;
    }
  }

  void performDrillImport(String id, RecoverySession session, DrillRun run) throws IOException {
    try (var workspace = BackupWorkspace.create(stateStore.workDir())) {
      Path sqlPath = workspace.directory().resolve("drill.sql");
      run.begin("DOWNLOAD", "Tải và kiểm tra Full Backup");
      BackupDownload backup = downloadFullBackup(id, workspace.directory());
      var metadata = backup.metadata();
      if (metadata.schemaVersion() != 1
          || metadata.sizeBytes() != Files.size(backup.archive())
          || metadata.databases() == null
          || metadata.databases().size() != BackupService.DATABASES.size()
          || !metadata.databases().containsAll(BackupService.DATABASES))
        throw new IllegalStateException();
      unpack(backup.archive(), sqlPath);
      verifyDumpCoordinates(sqlPath, metadata);
      List<String> tables = RecoveryPlanner.inventory(sqlPath);
      run.ok("SHA256, tọa độ và danh mục trong bản sao hợp lệ.");
      run.begin("EVIDENCE", "Kiểm tra bằng chứng của snapshot");
      DrillEvidence evidence = verification(metadata, tables, workspace.directory());
      boolean complete = evidence != null && DrillEvidence.CONTENT.equals(evidence.scope());
      if (complete) run.ok("Đã đối chiếu mã bản sao, SHA256 và tọa độ binlog.");
      else run.warn("Thiếu bằng chứng cùng mốc để xác minh cấu trúc, số dòng và nội dung ban đầu.");
      run.begin("IMPORT", "Thay dữ liệu trên mysql-recovery");
      confirmAvailable();
      session.replace(sqlPath);
      run.imported();
      run.begin("VERIFY", "Đối chiếu dữ liệu đã nạp");
      var target =
          CompareCatalog.finish(
              mysql, true, System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15));
      session.verifyTarget(target.uuid());
      var actual = DrillEvidence.read(mysql, true, target);
      session.verifyTarget(target.uuid());
      String mismatch = DrillEvidence.mismatch(tables, evidence, actual);
      if (mismatch != null) {
        run.mismatch(mismatch);
        throw new IllegalStateException("DRILL_MISMATCH");
      }
      run.verified(actual.size(), complete);
    }
  }

  BackupDownload downloadFullBackup(String backupId, Path dir) {
    if (!BackupService.BACKUP_ID.matcher(backupId).matches()) {
      throw new IllegalArgumentException("Mã backup không hợp lệ.");
    }
    Path metadataPath = dir.resolve(backupId + ".json");
    Path archivePath = dir.resolve(backupId + ".sql.gz");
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
      downloadArchive(r2, client, metadata, archivePath);
      return new BackupDownload(metadata, archivePath);
    } catch (IOException | S3Exception exception) {
      throw new IllegalStateException("Could not download the full backup.", exception);
    }
  }

  static void verifyDumpCoordinates(Path sql, BackupService.BackupMetadata metadata)
      throws IOException {
    if (metadata.binlogStartFile() == null || metadata.binlogStartPosition() < 4)
      throw new IllegalStateException("MISSING_START_COORDINATES");
    BackupService.BinlogStart found = null;
    try (var reader = Files.newBufferedReader(sql, java.nio.charset.StandardCharsets.ISO_8859_1)) {
      for (int n = 0; n < 512; n++) {
        String line = reader.readLine();
        if (line == null || line.startsWith("CREATE DATABASE ") || line.startsWith("USE ")) break;
        if (!line.startsWith("-- CHANGE ")) continue;
        var coordinates =
            BackupService.extractBinlogStart(
                line.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        if (found != null || coordinates == null)
          throw new IllegalStateException("DUMP_COORDINATE_MISMATCH");
        found = coordinates;
      }
    }
    if (found == null
        || !metadata.binlogStartFile().equals(found.file())
        || metadata.binlogStartPosition() != found.position())
      throw new IllegalStateException("DUMP_COORDINATE_MISMATCH");
  }

  static void downloadArchive(
      R2Storage r2, S3Client client, BackupService.BackupMetadata metadata, Path archive)
      throws IOException {
    r2.download(client, "full/" + metadata.backupId() + ".sql.gz", archive);
    if (!BackupService.sha256(archive).equalsIgnoreCase(metadata.sha256())) {
      throw new IllegalStateException("SHA256 full backup không khớp.");
    }
  }

  static void unpack(Path archive, Path sql) throws IOException {
    try (InputStream file = Files.newInputStream(archive);
        InputStream input = new java.util.zip.GZIPInputStream(file, 65536);
        OutputStream output = Files.newOutputStream(sql)) {
      byte[] buffer = new byte[65536];
      long untilCheck = 0;
      for (int read; (read = input.read(buffer)) != -1; ) {
        if (untilCheck <= 0) {
          untilCheck = Math.min(Files.getFileStore(sql).getUsableSpace() / 2, 16L << 20);
          if (untilCheck < buffer.length) {
            throw new IOException("Insufficient temporary space.");
          }
        }
        output.write(buffer, 0, read);
        untilCheck -= read;
      }
    }
  }

  record BackupDownload(BackupService.BackupMetadata metadata, Path archive) {}
}
