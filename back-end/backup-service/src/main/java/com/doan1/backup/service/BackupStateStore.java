package com.doan1.backup.service;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

@Component
public class BackupStateStore {
  private static final TypeReference<Map<String, Object>> STATUS_TYPE = new TypeReference<>() {};

  private final ObjectMapper objectMapper;
  private final Path stateDir;
  private final Path workDir;
  private final Path statusFile;
  private final Path auditFile;
  private final Clock clock;
  private final Instant startedAt;
  private final BackupProperties.Schedule schedule;
  private boolean scannedSinceStart;
  private Consumer<Map<String, Object>> onStatus;

  synchronized void onStatus(Consumer<Map<String, Object>> listener) {
    this.onStatus = listener;
  }

  public BackupStateStore(ObjectMapper objectMapper, BackupProperties properties, Clock clock) {
    this.objectMapper = objectMapper;
    this.stateDir = properties.stateDir();
    this.workDir = stateDir.resolve("work");
    this.statusFile = stateDir.resolve("status.json");
    this.auditFile = stateDir.resolve("audit.jsonl");
    this.clock = clock;
    this.startedAt = clock.instant();
    this.schedule =
        properties.schedule() == null
            ? new BackupProperties.Schedule(86400, 60)
            : properties.schedule();
  }

  @PostConstruct
  void initialize() throws IOException {
    BackupWorkspace.privateDirectory(stateDir);
    BackupWorkspace.privateDirectory(workDir);
    Map<String, Object> status = readStatus();
    if (status.get("lastSuccessfulDrillAt") == null
        && status.get("lastDrill") instanceof Map<?, ?> previous
        && verifiedDrill(previous)) {
      updateStatus(Map.of("lastSuccessfulDrillAt", previous.get("finishedAt")));
    }
    if ("RUNNING".equals(status.get("operationStatus"))) {
      if ("drill_restore".equals(status.get("operation"))
          && status.get("operationId") instanceof String jobId
          && (!(status.get("lastDrill") instanceof Map<?, ?> last)
              || !jobId.equals(last.get("jobId")))) {
        var end = clock.instant();
        var start = timestamp(status.get("operationStartedAt"), end);
        saveDrill(
            BackupService.fields(
                "jobId",
                jobId,
                "drillId",
                UUID.randomUUID().toString(),
                "startedAt",
                start.toString(),
                "finishedAt",
                end.toString(),
                "durationMs",
                Math.max(0, Duration.between(start, end).toMillis()),
                "scope",
                "FULL_RESTORE",
                "status",
                "FAIL",
                "FULL_RESTORE",
                "FAIL",
                "PITR_REPLAY",
                "NOT_RUN",
                "failedStep",
                status.getOrDefault("operationPhase", "INTERRUPTED"),
                "steps",
                List.of(),
                "verificationLevel",
                "NONE",
                "failureReason",
                "Dịch vụ khởi động lại khi đang diễn tập. Cần kiểm tra đích trước khi thử lại."));
      }
      updateStatus(
          Map.of(
              "operationStatus", "FAILED",
              "operationPhase", "FAILED",
              "operationCompletedAt", clock.instant().toString(),
              "operationError",
                  "Dịch vụ đã khởi động lại khi tác vụ chưa hoàn tất. Hãy kiểm tra kết quả trước khi thử lại."));
    }
  }

  public Path workDir() {
    return workDir;
  }

  public synchronized Map<String, Object> readStatus() throws IOException {
    if (Files.notExists(statusFile)) {
      return new LinkedHashMap<>();
    }
    var result = objectMapper.readValue(statusFile.toFile(), STATUS_TYPE);
    if (result == null) throw new IOException("Missing backup state");
    return result;
  }

  private static Instant timestamp(Object value, Instant fallback) {
    try {
      return value instanceof String text ? Instant.parse(text) : fallback;
    } catch (java.time.format.DateTimeParseException invalid) {
      return fallback;
    }
  }

  private static Long elapsed(Instant from, Instant until) {
    if (from == null || until == null || from.isAfter(until)) return null;
    return Duration.between(from, until).toMillis();
  }

  synchronized Map<String, Object> operationalStatus() throws IOException {
    return operationalStatus(readStatus());
  }

  private Map<String, Object> operationalStatus(Map<String, Object> status) {
    for (String key :
        List.of("lastFullBackupError", "lastBinlogArchiveError", "lastRestoreError")) {
      status.computeIfPresent(key, (k, value) -> BackupService.publicError(value.toString()));
    }
    status.computeIfPresent(
        "operationError",
        (k, value) ->
            "Tác vụ backup thất bại hoặc bị gián đoạn. Kiểm tra kết quả trước khi thử lại.");
    Instant now = clock.instant();
    status.put("workerStartedAt", startedAt.toString());
    status.put("stateAvailable", status.containsKey("updatedAt"));
    status.put("scanConfirmed", scannedSinceStart && status.get("lastBinlogScanAt") != null);
    if (!scannedSinceStart) status.put("binlogTimingKnown", false);
    BinlogWindow.describe(status, now, schedule.binlogArchiveSeconds());
    var full = status.get("lastFullBackup") instanceof Map<?, ?> item ? item : Map.of();
    Long age = elapsed(timestamp(full.get("createdAt"), null), now);
    status.put("fullBackupAgeSeconds", age == null ? null : age / 1000);
    status.put(
        "fullBackupOverdue",
        age != null && age / 1000 > 2 * Math.max(300, schedule.fullBackupSeconds()));
    var end =
        "RUNNING".equals(status.get("operationStatus"))
            ? now
            : timestamp(status.get("operationCompletedAt"), null);
    status.put(
        "operationDurationMs", elapsed(timestamp(status.get("operationStartedAt"), null), end));
    try {
      status.put("tempFreeBytes", Files.getFileStore(workDir).getUsableSpace());
    } catch (IOException unavailable) {
      status.put("tempFreeBytes", null);
    }
    return status;
  }

  public synchronized Map<String, Object> updateStatus(Map<String, ?> updates) throws IOException {
    Map<String, Object> status = readStatus();
    updates.forEach(status::put);
    if (updates.get("operationError") != null
        || updates.get("lastFullBackupError") != null
        || updates.get("lastBinlogArchiveError") != null
        || updates.get("lastRestoreError") != null)
      status.put("lastBackupErrorAt", clock.instant().toString());
    status.put("updatedAt", clock.instant().toString());
    Path temporary = statusFile.resolveSibling("status.tmp");
    objectMapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), status);
    try {
      Files.move(
          temporary,
          statusFile,
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException atomicMoveUnsupported) {
      Files.move(temporary, statusFile, StandardCopyOption.REPLACE_EXISTING);
    }
    if (updates.get("lastBinlogScanAt") != null) scannedSinceStart = true;
    if (onStatus != null) {
      try {
        onStatus.accept(operationalStatus(new LinkedHashMap<>(status)));
      } catch (RuntimeException failure) {
        // The state is already durable. A notification failure must not fail the job.
        org.slf4j.LoggerFactory.getLogger(BackupStateStore.class)
            .warn("Could not publish backup status");
      }
    }
    return status;
  }

  static boolean verifiedDrill(Map<?, ?> result) {
    return "PASS".equals(result.get("status"))
        && "PASS".equals(result.get("FULL_RESTORE"))
        && Boolean.TRUE.equals(result.get("imported"))
        && DrillEvidence.CONTENT.equals(result.get("verificationLevel"))
        && timestamp(result.get("finishedAt"), null) != null;
  }

  synchronized void saveDrill(Map<String, Object> result) throws IOException {
    Files.writeString(
        stateDir.resolve("drill-history.jsonl"),
        objectMapper.writeValueAsString(result) + System.lineSeparator(),
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
    var changes = new LinkedHashMap<String, Object>();
    changes.put("lastDrill", result);
    if (verifiedDrill(result)) changes.put("lastSuccessfulDrillAt", result.get("finishedAt"));
    updateStatus(changes);
  }

  public synchronized void audit(String actor, String action, String result, Map<String, ?> details)
      throws IOException {
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("at", clock.instant().toString());
    entry.put("actor", actor);
    entry.put("action", action);
    entry.put("result", result);
    entry.put("details", details);
    Files.writeString(
        auditFile,
        objectMapper.writeValueAsString(entry) + System.lineSeparator(),
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
  }
}
