package com.doan1.backup.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRoleInterceptor;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

class BackupControllerTests {
  private final BackupService backups = mock(BackupService.class);
  private final JwtPrincipalService principals = mock(JwtPrincipalService.class);
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() throws Exception {
    JwtPrincipalService jwtPrincipalService =
        new JwtPrincipalService(
            Base64.getEncoder()
                .encodeToString(
                    KeyPairGenerator.getInstance("RSA")
                        .generateKeyPair()
                        .getPublic()
                        .getEncoded())) {
          @Override
          public Principal authenticate(jakarta.servlet.http.HttpServletRequest request) {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer forbidden")) {
              throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin required");
            }
            return new Principal(UUID.randomUUID(), "Admin", "ADMIN");
          }

          @Override
          public Principal current(jakarta.servlet.http.HttpServletRequest request) {
            return new Principal(UUID.randomUUID(), "Admin", "ADMIN");
          }
        };
    when(principals.current(any()))
        .thenReturn(new JwtPrincipalService.Principal(UUID.randomUUID(), "Admin", "ADMIN"));
    mockMvc =
        standaloneSetup(new BackupController(backups, principals))
            .setControllerAdvice(new BackupExceptionHandler())
            .addInterceptors(new RequiresRoleInterceptor(jwtPrincipalService))
            .build();
  }

  @Test
  void preservesListResponseEnvelope() throws Exception {
    when(backups.listBackups()).thenReturn(List.of());

    mockMvc
        .perform(get("/api/admin/backups").header("Authorization", "Bearer token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray())
        .andExpect(jsonPath("$.content.length()").value(0));
  }

  @Test
  void startsFullBackupWithAcceptedResponse() throws Exception {
    when(backups.startFullBackup(any())).thenReturn(Map.of("jobId", "job-1", "status", "RUNNING"));

    mockMvc
        .perform(post("/api/admin/backups").header("Authorization", "Bearer token"))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.jobId").value("job-1"))
        .andExpect(jsonPath("$.status").value("RUNNING"));
  }

  @Test
  void refusesRestoreOutsideRecoveryInstance() throws Exception {
    mockMvc
        .perform(
            post("/api/admin/backups/restore")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content(
                    """
                    {"backupId":"doan1-full-20261209T120000Z","targetTime":"2026-12-09T12:30:00Z","target":"primary","confirmed":true}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").exists());

    verify(backups, never()).startRestore(any(), any(), any());
  }

  @Test
  void doesNotRegisterRemovedRestoreRoutes() throws Exception {
    MockMvc unadvised =
        standaloneSetup(new BackupController(backups, principals)).build();
    unadvised
        .perform(
            post("/api/admin/backups/restore/" + "preview")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isNotFound());

    unadvised
        .perform(
            post("/api/admin/backups/restore/" + "primary")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isNotFound());
  }


  @Test
  void propagatesAdminAuthorizationFailures() throws Exception {
    mockMvc
        .perform(get("/api/admin/backups").header("Authorization", "Bearer forbidden"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.detail").value("Admin required"));
  }
}
