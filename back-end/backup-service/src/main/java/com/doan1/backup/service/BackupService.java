package com.doan1.backup.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

@Service
public class BackupService {
  static final List<String> DATABASES =
      List.of(
          "doan1_identity",
          "doan1_profile",
          "doan1_catalog",
          "doan1_booking",
          "doan1_notification",
          "doan1_review");

  private static final Logger LOGGER = LoggerFactory.getLogger(BackupService.class);
  static final Pattern BACKUP_ID = Pattern.compile("doan1-full-\\d{8}T\\d{6}Z");
  static final Pattern BINLOG_NAME = Pattern.compile("doan1-bin\\.\\d{6}");
  private static final Pattern SOURCE_POSITION =
      Pattern.compile(
          "CHANGE REPLICATION SOURCE TO SOURCE_LOG_FILE='([^']+)', SOURCE_LOG_POS=(\\d+)");
  private static final Pattern LEGACY_POSITION =
      Pattern.compile("CHANGE MASTER TO MASTER_LOG_FILE='([^']+)', MASTER_LOG_POS=(\\d+)");
  static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private final BackupProperties properties;
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final ExecutorService backupExecutor;
  private final BackupStateOperations stateOperations;
  private final FullBackupService fullBackups;
  private final BinlogArchiveService binlogs;
  private final BackupRestoreService restores;
  private final AtomicBoolean jobRunning = new AtomicBoolean();
  private final ReentrantLock operationLock = new ReentrantLock();
  private final Path lockFile;
  private final BackupLogBuffer logs;
  private final BackupCompareService compare;
  private final Clock clock;

  public BackupService(
      BackupProperties properties,
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      @Qualifier("backupExecutor") ExecutorService backupExecutor,
      BackupLogBuffer logs,
      BackupCompareService compare,
      Clock clock) {
    this.properties = properties;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.backupExecutor = backupExecutor;
    this.logs = logs;
    this.compare = compare;
    this.clock = clock;
    this.stateOperations = new BackupStateOperations(stateStore);
    this.fullBackups =
        new FullBackupService(stateStore, mysql, r2, objectMapper, stateOperations, logs, clock);
    this.binlogs =
        new BinlogArchiveService(stateStore, mysql, r2, objectMapper, stateOperations, logs, clock);
    this.restores =
        new BackupRestoreService(
            properties, stateStore, mysql, r2, objectMapper, binlogs, stateOperations);
    this.lockFile = properties.stateDir().resolve("backup-worker.lock");
  }

  public Map<String, Object> status() {
    try {
      return stateStore.readStatus();
    } catch (IOException exception) {
      throw new IllegalStateException("Could not read backup status.", exception);
    }
  }

  public List<BackupMetadata> listBackups() {
    try (S3Client client = r2.openClient(true)) {
      List<BackupMetadata> backups = new ArrayList<>();
      for (S3Object object : r2.list(client, "metadata/")) {
        String key = object.key();
        if (!key.endsWith(".json") || key.endsWith("binlog-manifest.json")) {
          continue;
        }
        try (InputStream input =
            client.getObject(request -> request.bucket(r2.bucket()).key(key))) {
          BackupMetadata metadata = objectMapper.readValue(input, BackupMetadata.class);
          if (metadata.backupId() == null
              || !BACKUP_ID.matcher(metadata.backupId()).matches()
              || metadata.sha256() == null
              || metadata.sha256().isBlank()
              || metadata.createdAt() == null
              || metadata.databases() == null
              || metadata.binlogStartFile() == null) {
            throw new IllegalStateException(
                "Invalid backup metadata: " + Path.of(key).getFileName());
          }
          backups.add(metadata);
        }
      }
      backups.sort(Comparator.comparing(BackupMetadata::createdAt).reversed());
      return backups;
    } catch (IOException | S3Exception exception) {
      throw new IllegalStateException("Could not list R2 backups.", exception);
    }
  }

  public List<BackupBinlog> listBinlogs() {
    return binlogs.listBinlogs();
  }

  public Map<String, Object> startFullBackup(String actor) {
    return startJob(actor, "full_backup", this::fullBackup);
  }

  public Map<String, Object> startRestore(String actor, String backupId, String targetTime) {
    if (!BACKUP_ID.matcher(backupId).matches()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã backup không hợp lệ.");
    }
    parseOffsetDateTime(targetTime);
    return startJob(actor, "restore_recovery", () -> restoreToRecovery(backupId, targetTime));
  }

  public Map<String, Object> startDrill(String actor, String backupId) {
    if (backupId != null && !backupId.isBlank() && !BACKUP_ID.matcher(backupId.trim()).matches()) {
      throw new CodedResponseStatusException(
          HttpStatus.BAD_REQUEST, "Mã backup không hợp lệ.", ErrorCode.VALIDATION_FAILED);
    }
    return startJob(
        actor, "drill_restore", () -> performDrill(backupId == null ? null : backupId.trim()));
  }

  public Map<String, Object> latestDrill() {
    Map<String, Object> status = status();
    Object drill = status.get("lastDrill");
    if (!(drill instanceof Map<?, ?> drillMap)) {
      return fields(
          "drillId", null,
          "status", "NONE",
          "startedAt", null,
          "finishedAt", null,
          "durationMs", 0,
          "backupFile", null,
          "steps", List.of());
    }
    return new LinkedHashMap<>((Map<String, Object>) drillMap);
  }

  public Map<String, Object> compareData(String schema, List<String> tables) {
    if (!jobRunning.compareAndSet(false, true)) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT,
          "Đang có tác vụ backup, diễn tập, so sánh hoặc restore khác.",
          ErrorCode.CONFLICT);
    }
    try {
      return compare.compare(schema, tables);
    } finally {
      jobRunning.set(false);
    }
  }

  private boolean sameInstant(String first, String second) {
    try {
      return parseOffsetDateTime(first).isEqual(parseOffsetDateTime(second));
    } catch (RuntimeException exception) {
      return false;
    }
  }

  @Scheduled(
      fixedDelayString =
          "#{T(java.lang.Math).max(30, ${backup.schedule.binlog-archive-seconds:60}) * 1000}",
      initialDelay = 0)
  public void scheduledBinlogArchive() {
    try {
      archiveBinlogs();
    } catch (RuntimeException exception) {
      LOGGER.error("Scheduled binlog archive failed", exception);
    }
  }

  @Scheduled(
      fixedDelayString =
          "#{T(java.lang.Math).max(300, ${backup.schedule.full-backup-seconds:86400}) * 1000}",
      initialDelay = 0)
  public void scheduledFullBackup() {
    try {
      fullBackup();
    } catch (RuntimeException exception) {
      LOGGER.error("Scheduled full backup failed", exception);
    }
  }

  static BinlogStart extractBinlogStart(byte[] headerBytes) {
    String header = new String(headerBytes, StandardCharsets.UTF_8);
    for (Pattern pattern : List.of(SOURCE_POSITION, LEGACY_POSITION)) {
      Matcher matcher = pattern.matcher(header);
      if (matcher.find()) {
        return new BinlogStart(matcher.group(1), Long.parseLong(matcher.group(2)));
      }
    }
    return null;
  }

  static List<String> missingBinlogRanges(List<String> names) {
    List<Integer> suffixes =
        names.stream()
            .filter(name -> BINLOG_NAME.matcher(name).matches())
            .map(name -> Integer.parseInt(name.substring(name.lastIndexOf('.') + 1)))
            .sorted()
            .distinct()
            .toList();
    List<String> missing = new ArrayList<>();
    for (int index = 1; index < suffixes.size(); index++) {
      int previous = suffixes.get(index - 1);
      int current = suffixes.get(index);
      if (current != previous + 1) {
        missing.add((previous + 1) + ".." + (current - 1));
      }
    }
    return missing;
  }

  private Map<String, Object> startJob(
      String actor, String action, Callable<Map<String, Object>> operation) {
    if (!jobRunning.compareAndSet(false, true)) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT,
          "Đang có tác vụ backup, diễn tập, so sánh hoặc restore khác.",
          ErrorCode.CONFLICT);
    }
    String jobId = UUID.randomUUID().toString();
    try {
      updateStatus(
          fields(
              "operationId",
              jobId,
              "operation",
              action,
              "operationStatus",
              "RUNNING",
              "operationPhase",
              "QUEUED",
              "operationStartedAt",
              clock.instant().toString(),
              "operationError",
              null));
      audit(actor, action, "started", Map.of("jobId", jobId));
      backupExecutor.execute(() -> runJob(actor, action, jobId, operation));
      return Map.of("jobId", jobId, "status", "RUNNING");
    } catch (RuntimeException exception) {
      jobRunning.set(false);
      throw exception;
    }
  }

  private void runJob(
      String actor, String action, String jobId, Callable<Map<String, Object>> operation) {
    try {
      Map<String, Object> result = operation.call();
      audit(actor, action, "success", Map.of("jobId", jobId, "result", result));
      updateStatus(
          fields(
              "operationStatus",
              "SUCCEEDED",
              "operationPhase",
              "COMPLETE",
              "operationCompletedAt",
              clock.instant().toString(),
              "operationResult",
              result,
              "operationError",
              null));
    } catch (Exception exception) {
      LOGGER.error("Background operation {} failed", action, exception);
      recordJobFailure(actor, action, jobId, exception);
      try {
        updateStatus(
            fields(
                "operationStatus", "FAILED",
                "operationPhase", "FAILED",
                "operationCompletedAt", clock.instant().toString(),
                "operationError",
                    "Thao tác thất bại. Kiểm tra log backup-service để biết chi tiết."));
      } catch (RuntimeException statusFailure) {
        LOGGER.error("Could not persist failed backup job status", statusFailure);
      }
    } finally {
      jobRunning.set(false);
    }
  }

  private void recordJobFailure(String actor, String action, String jobId, Exception exception) {
    try {
      audit(actor, action, "failure", Map.of("jobId", jobId, "error", message(exception)));
    } catch (RuntimeException auditFailure) {
      LOGGER.error("Could not persist failed backup job audit", auditFailure);
    }
  }

  private Map<String, Object> fullBackup() {
    try {
      return withWorkerLock(fullBackups::performFullBackup);
    } catch (RuntimeException exception) {
      LOGGER.error("Full backup failed", exception);
      updateStatus(fields("lastFullBackupError", message(exception)));
      auditWorkerFailure("full_backup", exception);
      throw exception;
    }
  }

  private Map<String, Object> archiveBinlogs() {
    List<String> missing = new ArrayList<>();
    try {
      return withWorkerLock(() -> binlogs.performBinlogArchive(missing));
    } catch (RuntimeException exception) {
      missing.add(message(exception));
      LOGGER.error("Binary log archive failed", exception);
      updateStatus(fields("lastBinlogArchiveError", message(exception), "missingBinlogs", missing));
      auditWorkerFailure("archive_binlogs", exception);
      throw exception;
    }
  }

  private Map<String, Object> restoreToRecovery(String backupId, String targetTime) {
    try {
      mysql.executePrimarySql("FLUSH BINARY LOGS");
      archiveBinlogs();
      return withWorkerLock(() -> restores.performRestore(backupId, targetTime));
    } catch (RuntimeException exception) {
      LOGGER.error("PITR restore failed", exception);
      updateStatus(fields("lastRestoreError", message(exception)));
      auditWorkerFailure("restore_recovery", exception);
      throw exception;
    }
  }

  private Map<String, Object> performDrill(String requestedBackupId) {
    Instant startedAt = clock.instant();
    String drillId = UUID.randomUUID().toString();
    List<Map<String, Object>> steps = new ArrayList<>();
    String backupFile = null;
    String failureReason = null;
    String status = "PASS";
    try {
      List<BackupMetadata> backups = listBackups();
      if (backups.isEmpty()) {
        throw new IllegalStateException("Chưa có Full Backup để diễn tập.");
      }
      BackupMetadata selected =
          requestedBackupId == null
              ? backups.get(0)
              : backups.stream()
                  .filter(item -> item.backupId().equals(requestedBackupId))
                  .findFirst()
                  .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy Full Backup."));
      backupFile = selected.backupId();
      addDrillStep(steps, "Chọn Full Backup", "OK", backupFile);
      logs.append(
          BackupLogBuffer.Source.DRILL, BackupLogBuffer.Level.OK, "Chọn Full Backup " + backupFile);

      BackupRestoreService.BackupDownload download =
          restores.downloadFullBackup(selected.backupId());
      addDrillStep(steps, "Tải và kiểm tra SHA256", "OK", "SHA256 khớp.");
      logs.append(
          BackupLogBuffer.Source.DRILL,
          BackupLogBuffer.Level.OK,
          "Tải và kiểm tra SHA256 thành công");

      try {
        mysql.queryRecovery("SELECT 1");
      } catch (RuntimeException exception) {
        throw new IllegalStateException(
            "Không kết nối được mysql-recovery. Chạy "
                + "\"docker compose --profile recovery up -d mysql-recovery\".");
      }
      addDrillStep(steps, "Kiểm tra mysql-recovery", "OK", "Kết nối thành công.");
      logs.append(
          BackupLogBuffer.Source.DRILL,
          BackupLogBuffer.Level.OK,
          "mysql-recovery kết nối thành công");

      restores.performDrillImport(selected.backupId());
      addDrillStep(steps, "Nạp backup vào mysql-recovery", "OK", "Import hoàn tất.");
      logs.append(
          BackupLogBuffer.Source.DRILL,
          BackupLogBuffer.Level.OK,
          "Nạp Full Backup vào mysql-recovery hoàn tất");

      String primaryTableCount =
          mysql.query(
              "SELECT COUNT(*) FROM information_schema.tables "
                  + "WHERE table_schema IN ('doan1_identity','doan1_profile','doan1_catalog',"
                  + "'doan1_booking','doan1_notification','doan1_review')");
      String recoveryTableCount =
          mysql.queryRecovery(
              "SELECT COUNT(*) FROM information_schema.tables "
                  + "WHERE table_schema IN ('doan1_identity','doan1_profile','doan1_catalog',"
                  + "'doan1_booking','doan1_notification','doan1_review')");
      long primaryTables = Long.parseLong(primaryTableCount.trim());
      long recoveryTables = Long.parseLong(recoveryTableCount.trim());
      if (recoveryTables != primaryTables) {
        throw new IllegalStateException(
            "Số bảng recovery (" + recoveryTables + ") khác primary (" + primaryTables + ").");
      }
      addDrillStep(steps, "Xác minh dữ liệu", "OK", "Số bảng khớp: " + primaryTables + ".");
      logs.append(
          BackupLogBuffer.Source.DRILL,
          BackupLogBuffer.Level.OK,
          "Xác minh hoàn tất: số bảng khớp");
    } catch (Exception exception) {
      status = "FAIL";
      failureReason = message(exception);
      addDrillStep(steps, "Kết luận diễn tập", "FAIL", failureReason);
      logs.append(
          BackupLogBuffer.Source.DRILL,
          BackupLogBuffer.Level.FAIL,
          "Diễn tập restore thất bại: " + failureReason);
    }

    Instant finishedAt = clock.instant();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("drillId", drillId);
    result.put("status", status);
    result.put("startedAt", startedAt.toString());
    result.put("finishedAt", finishedAt.toString());
    result.put("durationMs", Duration.between(startedAt, finishedAt).toMillis());
    result.put("backupFile", backupFile);
    result.put("steps", steps);
    if (failureReason != null) {
      result.put("failureReason", failureReason);
    }
    updateStatus(Map.of("lastDrill", result));
    if ("FAIL".equals(status)) {
      throw new IllegalStateException(failureReason);
    }
    return result;
  }

  private void addDrillStep(
      List<Map<String, Object>> steps, String name, String stepStatus, String detail) {
    steps.add(BackupService.fields("name", name, "status", stepStatus, "detail", detail));
  }

  static String sha256(Path path) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      try (InputStream input = Files.newInputStream(path)) {
        byte[] buffer = new byte[1024 * 1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
          digest.update(buffer, 0, count);
        }
      }
      return java.util.HexFormat.of().formatHex(digest.digest());
    } catch (IOException | NoSuchAlgorithmException exception) {
      throw new IllegalStateException("Could not calculate SHA256.", exception);
    }
  }

  private <T> T withWorkerLock(Callable<T> action) {
    operationLock.lock();
    try {
      Files.createDirectories(lockFile.getParent());
      try (FileChannel channel =
              FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
          FileLock ignored = channel.lock()) {
        return action.call();
      }
    } catch (Exception exception) {
      throw propagate("Could not acquire the backup worker lock.", exception);
    } finally {
      operationLock.unlock();
    }
  }

  private void updateStatus(Map<String, ?> updates) {
    stateOperations.updateStatus(updates);
  }

  private void audit(String actor, String action, String result, Map<String, ?> details) {
    stateOperations.audit(actor, action, result, details);
  }

  private void auditWorkerFailure(String action, Exception exception) {
    try {
      stateStore.audit("worker", action, "failure", Map.of("error", message(exception)));
    } catch (IOException auditFailure) {
      LOGGER.error("Could not persist backup failure audit", auditFailure);
    }
  }

  static void deleteAfterFailure(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException exception) {
      LOGGER.warn("Could not remove temporary backup file {}", path.getFileName(), exception);
    }
  }

  static OffsetDateTime parseOffsetDateTime(String value) {
    try {
      return OffsetDateTime.parse(value);
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("Thời điểm cần múi giờ rõ ràng.", exception);
    }
  }

  static RuntimeException propagate(String message, Exception exception) {
    if (exception instanceof RuntimeException runtimeException) {
      return runtimeException;
    }
    return new IllegalStateException(message, exception);
  }

  static String message(Exception exception) {
    return exception.getMessage() == null
        ? exception.getClass().getSimpleName()
        : exception.getMessage();
  }

  static Map<String, Object> fields(Object... pairs) {
    Map<String, Object> fields = new LinkedHashMap<>();
    for (int index = 0; index < pairs.length; index += 2) {
      fields.put((String) pairs[index], pairs[index + 1]);
    }
    return fields;
  }

  record BinlogStart(String file, long position) {}

  record BackupMetadata(
      int schemaVersion,
      String backupId,
      String createdAt,
      String sha256,
      long sizeBytes,
      List<String> databases,
      String binlogStartFile,
      long binlogStartPosition) {}

  record BackupBinlog(String file, String sha256, long sizeBytes, String lastModified) {}
}
