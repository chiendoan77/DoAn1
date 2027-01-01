package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupStateStoreTests {
  @TempDir Path directory;

  @Test
  void keepsRecoveryUnavailableCodeWithoutExposingDiagnosticDetails() throws Exception {
    var store = new BackupStateStore(new ObjectMapper(), properties(), Clock.systemUTC());
    store.initialize();
    var failure = new IllegalStateException("RECOVERY_NOT_AVAILABLE private details");
    store.updateStatus(Map.of("lastRestoreError", BackupService.message(failure)));

    assertEquals("RECOVERY_NOT_AVAILABLE", store.operationalStatus().get("lastRestoreError"));
    store.updateStatus(Map.of("lastRestoreError", "unexpected private details"));
    assertEquals("BACKUP_FAILED", store.operationalStatus().get("lastRestoreError"));
  }

  @Test
  void readsAndUpdatesExistingWorkerStatusWithoutDroppingFields() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    Path statusFile = directory.resolve("status.json");
    mapper.writeValue(
        statusFile.toFile(),
        Map.of(
            "lastFullBackup",
            Map.of("backupId", "doan1-full-20261209T120000Z"),
            "operationStatus",
            "SUCCEEDED"));

    BackupStateStore stateStore = new BackupStateStore(mapper, properties(), Clock.systemUTC());
    stateStore.initialize();
    stateStore.updateStatus(Map.of("lastBinlogArchiveError", "temporary"));
    Map<String, Object> status = stateStore.readStatus();

    assertEquals(Map.of("backupId", "doan1-full-20261209T120000Z"), status.get("lastFullBackup"));
    assertEquals("SUCCEEDED", status.get("operationStatus"));
    assertEquals("temporary", status.get("lastBinlogArchiveError"));
    assertEquals(true, Files.exists(directory.resolve("work")));
  }

  @Test
  void restartCannotReuseAFreshScanAndFreezesInterruptedDuration() throws Exception {
    var now = java.time.Instant.parse("2026-12-27T00:00:00Z");
    var clock = Clock.fixed(now, java.time.ZoneOffset.UTC);
    var mapper = new ObjectMapper();
    var first = new BackupStateStore(mapper, properties(), clock);
    first.initialize();
    first.updateStatus(
        Map.of(
            "lastBinlogScanAt",
            now.toString(),
            "binlogTimingKnown",
            true,
            "operationId",
            "abc",
            "operationStatus",
            "RUNNING",
            "operationStartedAt",
            now.minusSeconds(60).toString()));
    assertEquals("IDLE", first.operationalStatus().get("binlogHealth"));
    var restarted = new BackupStateStore(mapper, properties(), clock);
    restarted.initialize();
    var status = restarted.operationalStatus();
    assertEquals("FAILED", status.get("operationStatus"));
    assertEquals("abc", status.get("operationId"));
    assertEquals(60000L, status.get("operationDurationMs"));
    assertEquals(now.toString(), status.get("lastBackupErrorAt"));
    assertEquals(false, status.get("scanConfirmed"));
    assertEquals("UNKNOWN", status.get("binlogHealth"));
    restarted.updateStatus(Map.of("lastBinlogScanAt", now.toString(), "binlogTimingKnown", true));
    assertEquals(true, restarted.operationalStatus().get("scanConfirmed"));
  }

  @Test
  void retainsVerifiedTimestampWhenLoadingPreMonitoringState() throws Exception {
    var mapper = new ObjectMapper();
    var instant = "2026-12-27T10:00:00Z";
    var previous =
        Map.of(
            "status",
            "PASS",
            "FULL_RESTORE",
            "PASS",
            "imported",
            true,
            "verificationLevel",
            DrillEvidence.CONTENT,
            "finishedAt",
            instant);
    mapper.writeValue(directory.resolve("status.json").toFile(), Map.of("lastDrill", previous));
    var store = new BackupStateStore(mapper, properties(), Clock.systemUTC());
    store.initialize();
    store.saveDrill(Map.of("status", "FAIL"));
    assertEquals(instant, store.readStatus().get("lastSuccessfulDrillAt"));
  }

  @Test
  void marksInterruptedWorkerJobFailedWhilePreservingBackupData() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    Path statusFile = directory.resolve("status.json");
    mapper.writeValue(
        statusFile.toFile(),
        Map.of(
            "lastFullBackup",
            Map.of("backupId", "doan1-full-20261209T120000Z"),
            "operationStatus",
            "RUNNING"));

    BackupStateStore stateStore = new BackupStateStore(mapper, properties(), Clock.systemUTC());
    stateStore.initialize();
    Map<String, Object> status = stateStore.readStatus();

    assertEquals("FAILED", status.get("operationStatus"));
    assertEquals("FAILED", status.get("operationPhase"));
    assertEquals(Map.of("backupId", "doan1-full-20261209T120000Z"), status.get("lastFullBackup"));
  }

  private BackupProperties properties() {
    return new BackupProperties(
        directory,
        new BackupProperties.Mysql("mysql", 3306, "backup", "password"),
        new BackupProperties.Recovery("mysql-recovery", 3306, "recovery-password"),
        new BackupProperties.R2("", "", "", "", "", "", "", "auto"),
        new BackupProperties.Schedule(86400, 60));
  }
}
