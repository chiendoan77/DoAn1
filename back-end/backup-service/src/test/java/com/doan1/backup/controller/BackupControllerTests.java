package com.doan1.backup.controller;

import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class BackupControllerTests {
    private final BackupService backups = mock(BackupService.class);
    private final JwtPrincipalService principals = mock(JwtPrincipalService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(principals.requireRole(any(), eq("ADMIN")))
                .thenReturn(new JwtPrincipalService.Principal(UUID.randomUUID(), "Admin", "ADMIN"));
        mockMvc = standaloneSetup(new BackupController(backups, principals))
                .setControllerAdvice(new BackupExceptionHandler())
                .build();
    }

    @Test
    void preservesListResponseEnvelope() throws Exception {
        when(backups.listBackups()).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/backups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void startsFullBackupWithAcceptedResponse() throws Exception {
        when(backups.startFullBackup(any())).thenReturn(Map.of("jobId", "job-1", "status", "RUNNING"));

        mockMvc.perform(post("/api/admin/backups"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobId").value("job-1"))
                .andExpect(jsonPath("$.status").value("RUNNING"));
    }

    @Test
    void refusesRestoreOutsideRecoveryInstance() throws Exception {
        mockMvc.perform(post("/api/admin/backups/restore")
                        .contentType("application/json")
                        .content("""
                                {"backupId":"doan1-full-20261209T120000Z","targetTime":"2026-12-09T12:30:00Z","target":"primary","confirmed":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").exists());

        verify(backups, never()).startRestore(any(), any(), any());
    }

    @Test
    void propagatesAdminAuthorizationFailures() throws Exception {
        when(principals.requireRole(any(), eq("ADMIN")))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin required"));

        mockMvc.perform(get("/api/admin/backups"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Admin required"));
    }
}
