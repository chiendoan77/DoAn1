package com.doan1.backup.controller;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.backup.service.BackupLogBuffer;
import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiresRole(Roles.ADMIN)
public class BackupController {
  private final BackupService backups;
  private final JwtPrincipalService principals;
  private final BackupLogBuffer logs;

  @Autowired
  public BackupController(
      BackupService backups, JwtPrincipalService principals, BackupLogBuffer logs) {
    this.backups = backups;
    this.principals = principals;
    this.logs = logs;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "UP");
  }

  @GetMapping("/api/admin/backups/status")
  public ResponseEntity<Map<String, Object>> status(HttpServletRequest request) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(backups.status());
  }

  @GetMapping("/api/admin/backups")
  public Map<String, Object> backups(HttpServletRequest request) {
    return Map.of("content", backups.listBackups());
  }

  @GetMapping("/api/admin/backups/binlogs")
  public Map<String, Object> binlogs(HttpServletRequest request) {
    return Map.of("content", backups.listBinlogs());
  }

  @GetMapping("/api/admin/backups/logs")
  public ResponseEntity<Map<String, Object>> logs(
      jakarta.servlet.http.HttpServletRequest request,
      @org.springframework.web.bind.annotation.RequestParam(required = false) String after) {
    long afterSeq = 0;
    if (after != null && !after.isBlank()) {
      try {
        afterSeq = Long.parseLong(after.trim());
      } catch (NumberFormatException exception) {
        throw new CodedResponseStatusException(
            HttpStatus.BAD_REQUEST, "Tham số after phải là số.", ErrorCode.VALIDATION_FAILED);
      }
      if (afterSeq < 0) {
        throw new CodedResponseStatusException(
            HttpStatus.BAD_REQUEST, "Tham số after không được âm.", ErrorCode.VALIDATION_FAILED);
      }
    }
    Map<String, Object> body =
        Map.of(
            "entries", logs.entriesAfter(afterSeq),
            "lastSeq", logs.lastSeq(),
            "bufferStartSeq", logs.bufferStartSeq());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @PostMapping("/api/admin/backups")
  public ResponseEntity<Map<String, Object>> createBackup(HttpServletRequest request) {
    String actor = principals.current(request).accountId().toString();
    return ResponseEntity.accepted().body(backups.startFullBackup(actor));
  }

  @PostMapping("/api/admin/backups/binlogs/prepare")
  public ResponseEntity<Map<String, Object>> prepareBinlogs(
      HttpServletRequest request, @RequestBody(required = false) PrepareRequest input) {
    String actor = principals.current(request).accountId().toString();
    if (input == null || !Boolean.TRUE.equals(input.confirmed()))
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Phải xác nhận chuyển binlog trên MySQL chính.");
    return ResponseEntity.accepted().body(backups.startPrepareBinlogs(actor));
  }

  public record PrepareRequest(Boolean confirmed) {}

  @PostMapping("/api/admin/backups/drill")
  public ResponseEntity<Map<String, Object>> drill(
      HttpServletRequest request, @RequestBody(required = false) DrillRequest input) {
    String actor = principals.current(request).accountId().toString();
    if (input == null || !Boolean.TRUE.equals(input.confirmed()))
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Phải xác nhận thay dữ liệu trên mysql-recovery.");
    String backupId = input.backupId();
    return ResponseEntity.accepted().body(backups.startDrill(actor, backupId));
  }

  @GetMapping("/api/admin/backups/drill/latest")
  public Map<String, Object> latestDrill(HttpServletRequest request) {
    return backups.latestDrill();
  }

  @PostMapping("/api/admin/backups/compare")
  public ResponseEntity<Map<String, Object>> compare(
      HttpServletRequest request, @RequestBody CompareRequest input) {
    principals.current(request);
    Map<String, Object> body =
        backups.compareData(
            input == null ? null : input.schema(), input == null ? null : input.tables());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @PostMapping("/api/admin/backups/restore")
  public ResponseEntity<Map<String, Object>> restore(
      HttpServletRequest request, @RequestBody(required = false) RestoreRequest input) {
    if (input == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu nội dung yêu cầu restore.");
    }
    String actor = principals.current(request).accountId().toString();
    if (!Boolean.TRUE.equals(input.confirmed())
        || !("recovery".equalsIgnoreCase(input.target() == null ? "recovery" : input.target()))) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Phải xác nhận restore vào recovery instance độc lập.");
    }
    if (input.backupId() == null
        || input.backupId().isBlank()
        || input.targetTime() == null
        || input.targetTime().isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu backupId hoặc targetTime.");
    }
    return ResponseEntity.accepted()
        .body(backups.startRestore(actor, input.backupId().trim(), input.targetTime().trim()));
  }

  public record RestoreRequest(
      String backupId, String targetTime, String target, Boolean confirmed) {}

  public record DrillRequest(String backupId, Boolean confirmed) {}

  public record CompareRequest(String schema, java.util.List<String> tables) {}
}
