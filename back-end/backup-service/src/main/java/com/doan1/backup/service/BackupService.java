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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.model.S3Exception;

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

  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final BackupMetadataReader metadata;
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
  private final BackupMetrics metrics;

  public BackupService(
      BackupProperties properties,
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      @Qualifier("backupExecutor") ExecutorService backupExecutor,
      BackupLogBuffer logs,
      BackupCompareService compare,
      Clock clock,
      BackupMetrics metrics) {
    this.metrics = metrics;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.metadata = new BackupMetadataReader(r2, objectMapper);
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
        new BackupRestoreService(properties, stateStore, mysql, r2, objectMapper, stateOperations);
    this.lockFile = properties.stateDir().resolve("backup-worker.lock");
  }

  public void onStatus(Consumer<Map<String, Object>> listener) {
    stateStore.onStatus(
        status -> {
          status.put("r2Warnings", r2.warnings());
          listener.accept(status);
        });
  }

  public Map<String, Object> status() {
    try {
      var status = stateStore.operationalStatus();
      status.put("r2Warnings", r2.warnings());
      return status;
    } catch (IOException exception) {
      throw new IllegalStateException("Could not read backup status.", exception);
    }
  }

  public List<BackupMetadata> listBackups() {
    return metadata.listBackups();
  }

  public List<BackupBinlog> listBinlogs() {
    return binlogs.listBinlogs();
  }

  public Map<String, Object> startFullBackup(String actor) {
    return startJob(actor, "full_backup", this::fullBackup);
  }

  public Map<String, Object> startPrepareBinlogs(String actor) {
    if (operationLock.isLocked())
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Worker đang bận.", ErrorCode.CONFLICT);
    return startJob(actor, "prepare_binlogs", () -> archiveBinlogs(true));
  }

  public Map<String, Object> startRestore(String actor, String backupId, String targetTime) {
    restores.confirmAvailable();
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
    restores.confirmAvailable();
    if (jobRunning.get() || operationLock.isLocked()) throw recoveryBusy();
    RecoverySession session;
    try {
      session = mysql.reserveRecovery();
    } catch (IOException | IllegalStateException failure) {
      throw recoveryBusy();
    }
    String jobId = UUID.randomUUID().toString();
    try {
      return startJob(
          actor,
          "drill_restore",
          jobId,
          () -> {
            try (session) {
              return withWorkerLock(() -> performDrill(jobId, backupId, session));
            }
          });
    } catch (RuntimeException failure) {
      session.close();
      throw failure;
    }
  }

  private static CodedResponseStatusException recoveryBusy() {
    return new CodedResponseStatusException(
        HttpStatus.CONFLICT,
        "Không thể giữ khóa mysql-recovery. Kiểm tra đích, phiên điều tra và tác vụ đang chạy.",
        ErrorCode.CONFLICT);
  }

  public Map<String, Object> latestDrill() {
    Map<String, Object> status = status();
    Object drill = status.get("lastDrill");
    if ("drill_restore".equals(status.get("operation"))
        && "RUNNING".equals(status.get("operationStatus"))
        && (!(drill instanceof Map<?, ?> previous)
            || !java.util.Objects.equals(status.get("operationId"), previous.get("jobId"))))
      return fields(
          "status",
          "RUNNING",
          "jobId",
          status.get("operationId"),
          "startedAt",
          status.get("operationStartedAt"),
          "steps",
          List.of());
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
    var latest = new LinkedHashMap<>((Map<String, Object>) drillMap);
    if ("PASS".equals(latest.get("status")) && !BackupStateStore.verifiedDrill(latest)) {
      latest.put("status", "PARTIAL");
      latest.put("FULL_RESTORE", "PARTIAL");
      latest.put("PITR_REPLAY", "NOT_RUN");
      latest.put("verificationLevel", "LEGACY_UNVERIFIED");
    }
    return latest;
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
    return startJob(actor, action, UUID.randomUUID().toString(), operation);
  }

  private Map<String, Object> startJob(
      String actor, String action, String jobId, Callable<Map<String, Object>> operation) {
    if (!jobRunning.compareAndSet(false, true)) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT,
          "Đang có tác vụ backup, diễn tập, so sánh hoặc restore khác.",
          ErrorCode.CONFLICT);
    }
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
              "operationCompletedAt",
              null,
              "operationResult",
              null,
              "operationError",
              null));
      audit(actor, action, "started", Map.of("jobId", jobId));
      backupExecutor.execute(
          () -> metrics.measure(action, false, () -> runJob(actor, action, jobId, operation)));
      return Map.of("jobId", jobId, "status", "RUNNING");
    } catch (RuntimeException exception) {
      try {
        failJob(actor, action, jobId, exception);
      } finally {
        jobRunning.set(false);
      }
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
      failJob(actor, action, jobId, exception);
    } finally {
      jobRunning.set(false);
    }
  }

  private void failJob(String actor, String action, String jobId, Exception exception) {
    LOGGER
        .atError()
        .addKeyValue("task", action)
        .addKeyValue("jobId", jobId)
        .addKeyValue("error", message(exception))
        .log("backup_job_failed");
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
      LOGGER.error("Could not persist failed backup job status {}", message(statusFailure));
    }
  }

  private void recordJobFailure(String actor, String action, String jobId, Exception exception) {
    try {
      audit(actor, action, "failure", Map.of("jobId", jobId, "error", message(exception)));
    } catch (RuntimeException auditFailure) {
      LOGGER.error("Could not persist failed backup job audit {}", message(auditFailure));
    }
  }

  Map<String, Object> fullBackup() {
    try {
      return withWorkerLock(fullBackups::performFullBackup);
    } catch (RuntimeException exception) {
      LOGGER.error("Full backup failed {}", message(exception));
      updateStatus(fields("lastFullBackupError", message(exception)));
      auditWorkerFailure("full_backup", exception);
      throw exception;
    }
  }

  Map<String, Object> archiveBinlogs(boolean prepare) {
    try {
      return withWorkerLock(
          () -> {
            binlogs.performBinlogArchive(prepare);
            var result = status();
            return fields(
                "lastBinlogScanAt",
                result.get("lastBinlogScanAt"),
                "lastVerifiedCommitAt",
                result.get("lastVerifiedCommitAt"),
                "binlogHealth",
                result.get("binlogHealth"));
          });
    } catch (RuntimeException exception) {
      LOGGER.error("Binary log archive failed {}", message(exception));
      auditWorkerFailure("archive_binlogs", exception);
      throw exception;
    }
  }

  private Map<String, Object> restoreToRecovery(String backupId, String targetTime) {
    try {
      return withWorkerLock(() -> restores.performRestore(backupId, targetTime));
    } catch (RuntimeException exception) {
      LOGGER.error("PITR restore failed {}", message(exception));
      updateStatus(fields("lastRestoreError", message(exception)));
      auditWorkerFailure("restore_recovery", exception);
      throw exception;
    }
  }

  private Map<String, Object> performDrill(
      String jobId, String requested, RecoverySession session) {
    DrillRun run = new DrillRun(jobId, clock, stateOperations);
    try {
      String id =
          requested == null || requested.isBlank()
              ? listBackups().getFirst().backupId()
              : requested.trim();
      run.selected(id);
      restores.performDrillImport(id, session, run);
    } catch (Exception failure) {
      run.failed();
    }
    var result = run.finish();
    try {
      stateStore.saveDrill(result);
    } catch (IOException failure) {
      throw new IllegalStateException("Không lưu được lịch sử diễn tập.", failure);
    }
    String status = (String) result.get("status");
    logs.append(
        BackupLogBuffer.Source.DRILL,
        switch (status) {
          case "PASS" -> BackupLogBuffer.Level.OK;
          case "PARTIAL" -> BackupLogBuffer.Level.WARN;
          default -> BackupLogBuffer.Level.FAIL;
        },
        "FULL_RESTORE " + status + " · PITR_REPLAY NOT_RUN · " + result.get("verificationLevel"));
    if ("FAIL".equals(status))
      throw new IllegalStateException((String) result.get("failureReason"));
    return result;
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
        BackupWorkspace.cleanAbandoned(stateStore.workDir());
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
      LOGGER.error("Could not persist backup failure audit {}", message(auditFailure));
    }
  }

  static void deleteAfterFailure(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException exception) {
      LOGGER.warn("Could not remove temporary backup file");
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
    if (exception instanceof S3Exception error) {
      return switch (error.statusCode()) {
        case 401, 403 -> "R2_ACCESS_DENIED";
        case 404 -> "R2_NOT_FOUND";
        case 412 -> "R2_CONFLICT";
        default -> "R2_UNAVAILABLE";
      };
    }
    if (exception instanceof software.amazon.awssdk.core.exception.SdkException)
      return "R2_UNAVAILABLE";
    return publicError(exception.getMessage());
  }

  static String publicError(String error) {
    if (error == null) return "BACKUP_FAILED";
    String code = error.split("[ .]", 2)[0];
    return switch (code) {
      case "R2_ACCESS_DENIED",
          "R2_NOT_FOUND",
          "R2_CONFLICT",
          "R2_UNAVAILABLE",
          "R2_CONFIGURATION_INVALID",
          "R2_IMAGE_BUCKET_CONFLICT",
          "SOURCE_HISTORY_UNCERTAIN",
          "BINLOG_NAME_CONFLICT",
          "BINLOG_ROTATION_UNCONFIRMED",
          "BINLOG_INDEX_CHANGED_OR_UNAVAILABLE",
          "BINLOG_SIZE_MISMATCH",
          "BINLOG_SHA256_MISMATCH",
          "BINLOG_UPLOAD_MISMATCH",
          "MISSING_BINLOG_SHA256",
          "BINLOG_GAP",
          "BINLOG_TIMING_UNVERIFIED",
          "BINLOG_GAP_OR_UNPROVEN_TARGET",
          "INVALID_OR_UNSUPPORTED_BINLOG",
          "MYSQL_COMMAND_FAILED",
          "INSUFFICIENT_TEMP_SPACE",
          "UNSAFE_RECOVERY_TARGET",
          "DUMP_COORDINATE_MISMATCH",
          "MISSING_START_COORDINATES",
          "TARGET_BEFORE_DUMP",
          "TARGET_BEFORE_OR_AT_DUMP",
          "UNPROVEN_BINLOG_TAIL",
          "OBJECT_CHANGED",
          "INVALID_BACKUP_START" ->
          code;
      default -> "BACKUP_FAILED";
    };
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
