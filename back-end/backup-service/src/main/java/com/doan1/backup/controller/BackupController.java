package com.doan1.backup.controller;

import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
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
        requireAdmin(request);
        return backups.status();
    }

    @GetMapping({"/api/admin/backups", "/backups"})
    public Map<String, Object> backups(HttpServletRequest request) {
        requireAdmin(request);
        return Map.of("content", backups.listBackups());
    }

    @GetMapping({"/api/admin/backups/binlogs", "/binlogs"})
    public Map<String, Object> binlogs(HttpServletRequest request) {
        requireAdmin(request);
        return Map.of("content", backups.listBinlogs());
    }

    @PostMapping({"/api/admin/backups", "/backups"})
    public ResponseEntity<Map<String, Object>> createBackup(HttpServletRequest request) {
        String actor = requireAdmin(request);
        return ResponseEntity.accepted().body(backups.startFullBackup(actor));
    }

    @PostMapping({"/api/admin/backups/restore", "/restore"})
    public ResponseEntity<Map<String, Object>> restore(
            HttpServletRequest request,
            @RequestBody RestoreRequest input) {
        String actor = requireAdmin(request);
        if (!Boolean.TRUE.equals(input.confirmed())
                || !("recovery".equalsIgnoreCase(input.target() == null ? "recovery" : input.target()))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Phải xác nhận restore vào recovery instance độc lập.");
        }
        if (input.backupId() == null || input.backupId().isBlank()
                || input.targetTime() == null || input.targetTime().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu backupId hoặc targetTime.");
        }
        return ResponseEntity.accepted()
                .body(backups.startRestore(actor, input.backupId().trim(), input.targetTime().trim()));
    }

    private String requireAdmin(HttpServletRequest request) {
        return principals.requireRole(request, "ADMIN").accountId().toString();
    }

    public record RestoreRequest(String backupId, String targetTime, String target, Boolean confirmed) {
    }
}
