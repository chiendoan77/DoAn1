package com.doan1.backup.controller;

import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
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

  public BackupController(BackupService backups, JwtPrincipalService principals) {
    this.backups = backups;
    this.principals = principals;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "UP");
  }

  @GetMapping({"/api/admin/backups/status", "/status"})
  public Map<String, Object> status(HttpServletRequest request) {
    return backups.status();
  }

  @GetMapping({"/api/admin/backups", "/backups"})
  public Map<String, Object> backups(HttpServletRequest request) {
    return Map.of("content", backups.listBackups());
  }

  @GetMapping({"/api/admin/backups/binlogs", "/binlogs"})
  public Map<String, Object> binlogs(HttpServletRequest request) {
    return Map.of("content", backups.listBinlogs());
  }

  @PostMapping({"/api/admin/backups", "/backups"})
  public ResponseEntity<Map<String, Object>> createBackup(HttpServletRequest request) {
    String actor = principals.current(request).accountId().toString();
    return ResponseEntity.accepted().body(backups.startFullBackup(actor));
  }

  @PostMapping({"/api/admin/backups/restore", "/restore"})
  public ResponseEntity<Map<String, Object>> restore(
      HttpServletRequest request, @RequestBody RestoreRequest input) {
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

  @PostMapping("/api/admin/backups/restore/preview")
  public Map<String, Object> previewPrimaryRestore(
      HttpServletRequest request, @RequestBody PrimaryRestorePreviewRequest input) {
    String actor = principals.current(request).accountId().toString();
    if (input.backupId() == null
        || input.backupId().isBlank()
        || input.targetTime() == null
        || input.targetTime().isBlank()
        || input.database() == null
        || input.database().isBlank()
        || !BackupService.isSupportedDatabase(input.database().trim())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Thiếu thông tin hoặc schema cần khôi phục không hợp lệ.");
    }
    return backups.previewPrimaryRestore(
        actor, input.backupId().trim(), input.targetTime().trim(), input.database().trim());
  }

  @PostMapping("/api/admin/backups/restore/primary")
  public ResponseEntity<Map<String, Object>> restorePrimarySchema(
      HttpServletRequest request, @RequestBody PrimaryRestoreRequest input) {
    String actor = principals.current(request).accountId().toString();
    if (input.backupId() == null
        || input.backupId().isBlank()
        || input.targetTime() == null
        || input.targetTime().isBlank()
        || input.database() == null
        || input.database().isBlank()
        || input.previewId() == null
        || input.previewId().isBlank()
        || input.confirmedDatabase() == null
        || !input.database().trim().equals(input.confirmedDatabase())
        || !input.writesPaused()
        || !BackupService.isSupportedDatabase(input.database().trim())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Xác nhận dừng ghi dữ liệu, nhập schema chính xác và gửi preview hợp lệ.");
    }
    return ResponseEntity.accepted()
        .body(
            backups.startPrimaryRestore(
                actor,
                input.backupId().trim(),
                input.targetTime().trim(),
                input.database().trim(),
                input.previewId().trim(),
                input.confirmedDatabase(),
                input.writesPaused()));
  }

  public record RestoreRequest(
      String backupId, String targetTime, String target, Boolean confirmed) {}

  public record PrimaryRestorePreviewRequest(String backupId, String targetTime, String database) {}

  public record PrimaryRestoreRequest(
      String backupId,
      String targetTime,
      String database,
      String previewId,
      String confirmedDatabase,
      boolean writesPaused) {}
}
