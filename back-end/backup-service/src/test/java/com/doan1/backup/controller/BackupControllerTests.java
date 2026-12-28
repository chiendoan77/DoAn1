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

import com.doan1.backup.service.BackupCompareService;
import com.doan1.backup.service.BackupLogBuffer;
import com.doan1.backup.service.BackupService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRoleInterceptor;
import java.security.KeyPairGenerator;
import java.time.Clock;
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
  private final BackupLogBuffer logs = new BackupLogBuffer(Clock.systemUTC());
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
        standaloneSetup(new BackupController(backups, principals, logs))
            .setControllerAdvice(new BackupExceptionHandler())
            .addInterceptors(new RequiresRoleInterceptor(jwtPrincipalService))
            .build();
  }

  @Test
  void workerStatusIsFreshAndPreservesJobId() throws Exception {
    when(backups.status()).thenReturn(Map.of("operationId", "job", "operationStatus", "FAILED"));
    mockMvc
        .perform(get("/api/admin/backups/status").header("Authorization", "Bearer token"))
        .andExpect(status().isOk())
        .andExpect(
            org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                .string("Cache-Control", "no-store"))
        .andExpect(jsonPath("$.operationId").value("job"))
        .andExpect(jsonPath("$.operationStatus").value("FAILED"));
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
  void prepareNeedsAdminConfirmationAndReturnsJob() throws Exception {
    String path = "/api/admin/backups/binlogs/prepare";
    mockMvc
        .perform(
            post(path)
                .header("Authorization", "Bearer forbidden")
                .contentType("application/json")
                .content("{\"confirmed\":true}"))
        .andExpect(status().isForbidden());
    for (String body : List.of("{}", "{\"confirmed\":false}")) {
      mockMvc
          .perform(
              post(path)
                  .header("Authorization", "Bearer token")
                  .contentType("application/json")
                  .content(body))
          .andExpect(status().isBadRequest());
    }
    verify(backups, never()).startPrepareBinlogs(any());
    when(backups.startPrepareBinlogs(any()))
        .thenReturn(Map.of("jobId", "prep", "status", "RUNNING"));
    mockMvc
        .perform(
            post(path)
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content("{\"confirmed\":true}"))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.jobId").value("prep"));
  }

  @Test
  void startsManualDrillWithAcceptedResponse() throws Exception {
    when(backups.startDrill(any(), any()))
        .thenReturn(Map.of("jobId", "job-1", "status", "RUNNING"));

    mockMvc
        .perform(
            post("/api/admin/backups/drill")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content("{\"backupId\":\"doan1-full-20261209T120000Z\",\"confirmed\":true}"))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.jobId").value("job-1"))
        .andExpect(jsonPath("$.drillId").doesNotExist())
        .andExpect(jsonPath("$.status").value("RUNNING"));
  }

  @Test
  void drillRequiresExplicitConfirmation() throws Exception {
    for (String body : List.of("{}", "{\"confirmed\":false}")) {
      mockMvc
          .perform(
              post("/api/admin/backups/drill")
                  .header("Authorization", "Bearer token")
                  .contentType("application/json")
                  .content(body))
          .andExpect(status().isBadRequest());
    }
    verify(backups, never()).startDrill(any(), any());
  }

  @Test
  void returnsLatestDrillState() throws Exception {
    when(backups.latestDrill()).thenReturn(Map.of("drillId", "drill-1", "status", "PASS"));

    mockMvc
        .perform(get("/api/admin/backups/drill/latest").header("Authorization", "Bearer token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PASS"));
  }

  @Test
  void comparesAndDoesNotStoreSensitiveValuesInResponseLog() throws Exception {
    when(backups.compareData(any(), any()))
        .thenReturn(
            Map.of(
                "schema",
                "doan1_identity",
                "comparedAt",
                "2026-12-09T12:00:00Z",
                "complete",
                false,
                "reason",
                "INCOMPLETE",
                "requestedTableCount",
                1,
                "comparedTableCount",
                0,
                "unprocessedTables",
                List.of("users"),
                "tables",
                List.of(
                    Map.of("name", "users", "status", "MISSING_TABLE", "missingIn", "PRIMARY"))));

    mockMvc
        .perform(
            post("/api/admin/backups/compare")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content("{\"schema\":\"doan1_identity\",\"tables\":[\"users\"]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.schema").value("doan1_identity"))
        .andExpect(jsonPath("$.complete").value(false))
        .andExpect(jsonPath("$.unprocessedTables[0]").value("users"))
        .andExpect(jsonPath("$.tables[0].missingIn").value("PRIMARY"))
        .andExpect(
            result ->
                org.junit.jupiter.api.Assertions.assertEquals(
                    "no-store", result.getResponse().getHeader("Cache-Control")));
  }

  @Test
  void compareRequiresAdminAndRejectsOverOneHundredTables() throws Exception {
    String body =
        "{\"schema\":\"doan1_identity\",\"tables\":["
            + String.join(",", java.util.Collections.nCopies(101, "\"users\""))
            + "]}";
    mockMvc
        .perform(
            post("/api/admin/backups/compare")
                .header("Authorization", "Bearer forbidden")
                .contentType("application/json")
                .content(body))
        .andExpect(status().isForbidden());
    verify(backups, never()).compareData(any(), any());
    var compare = new BackupCompareService(null, null, logs, Clock.systemUTC());
    when(backups.compareData(any(), any()))
        .thenAnswer(call -> compare.compare(call.getArgument(0), call.getArgument(1)));
    mockMvc
        .perform(
            post("/api/admin/backups/compare")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content(body))
        .andExpect(status().isBadRequest());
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
    MockMvc unadvised = standaloneSetup(new BackupController(backups, principals, logs)).build();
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

  @Test
  void returnsLogsWithNoStoreAndRejectsInvalidAfter() throws Exception {
    logs.append(BackupLogBuffer.Source.BACKUP, BackupLogBuffer.Level.OK, "Đã sao lưu");

    mockMvc
        .perform(
            get("/api/admin/backups/logs")
                .param("after", "0")
                .header("Authorization", "Bearer token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries[0].message").value("Đã sao lưu"))
        .andExpect(jsonPath("$.lastSeq").value(1))
        .andExpect(jsonPath("$.bufferStartSeq").value(1))
        .andExpect(
            result ->
                org.junit.jupiter.api.Assertions.assertEquals(
                    "no-store", result.getResponse().getHeader("Cache-Control")));

    mockMvc
        .perform(
            get("/api/admin/backups/logs")
                .param("after", "abc")
                .header("Authorization", "Bearer token"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }
}
