package com.doan1.backup.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keep the API and local history free of SQL output and exception text. */
final class DrillRun {
  private final Clock clock;
  private final BackupStateOperations state;
  private final Instant started;
  private final Map<String, Object> result = new LinkedHashMap<>();
  private final List<Map<String, Object>> steps = new ArrayList<>();
  private String step;
  private String name;
  private String status = "FAIL";

  DrillRun(String jobId, Clock clock, BackupStateOperations state) {
    this.state = state;
    this.clock = clock;
    started = clock.instant();
    result.put("drillId", UUID.randomUUID().toString());
    result.put("jobId", jobId);
    result.put("startedAt", started.toString());
    result.put("backupFile", null);
    result.put("scope", "FULL_RESTORE");
    result.put("PITR_REPLAY", "NOT_RUN");
    result.put("verificationLevel", "NONE");
    result.put("imported", false);
    result.put("steps", steps);
    begin("SELECT_BACKUP", "Chọn Full Backup");
  }

  void selected(String id) {
    result.put("backupFile", id + ".sql.gz");
    ok(id);
  }

  void begin(String step, String name) {
    this.step = step;
    this.name = name;
    state.updateStatus(Map.of("operationPhase", step));
  }

  void ok(String detail) {
    add("OK", detail);
  }

  void warn(String detail) {
    add("WARN", detail);
  }

  private void add(String status, String detail) {
    steps.add(Map.of("name", name, "status", status, "detail", detail));
  }

  void imported() {
    result.put("imported", true);
    result.put("verificationLevel", "IMPORTED");
    ok("Đã nạp xong, chờ kiểm chứng.");
  }

  void mismatch(String code) {
    result.put("mismatch", code);
  }

  void verified(int count, boolean complete) {
    result.put("verifiedTables", count);
    result.put("verificationLevel", complete ? DrillEvidence.CONTENT : DrillEvidence.LIMITED);
    status = complete ? "PASS" : "PARTIAL";
    if (complete) ok("Khớp cấu trúc, Flyway, số dòng và nội dung của " + count + " bảng.");
    else warn("Khớp danh mục " + count + " bảng. Chưa xác minh được nội dung theo snapshot.");
  }

  void failed() {
    status = "FAIL";
    result.put("failedStep", step);
    String detail = "Không hoàn tất bước " + name + ".";
    result.put("failureReason", detail);
    add("FAIL", detail);
  }

  Map<String, Object> finish() {
    Instant end = clock.instant();
    result.put("finishedAt", end.toString());
    result.put("durationMs", Duration.between(started, end).toMillis());
    result.put("status", status);
    result.put("FULL_RESTORE", status);
    return result;
  }
}
