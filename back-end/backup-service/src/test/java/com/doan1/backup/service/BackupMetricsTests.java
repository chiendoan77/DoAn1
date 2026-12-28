package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupMetricsTests {
  @TempDir Path dir;
  private final Clock clock = mock(Clock.class);
  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private final Instant start = Instant.parse("2026-12-27T12:00:00Z");
  private BackupStateStore state;
  private BackupMetrics metrics;

  private void advance(long seconds) {
    Instant now = start.plusSeconds(seconds);
    when(clock.instant()).thenReturn(now);
    when(clock.millis()).thenReturn(now.toEpochMilli());
  }

  @BeforeEach
  void setup() throws Exception {
    advance(0);
    state =
        new BackupStateStore(
            new ObjectMapper(),
            new BackupProperties(dir, null, null, null, new BackupProperties.Schedule(86400, 60)),
            clock);
    state.initialize();
    metrics = new BackupMetrics(state, clock, registry);
  }

  private double gauge(String name, String... tags) {
    return registry.get("backup." + name).tags(tags).gauge().value();
  }

  @Test
  void missingOrUnreadableStateInvalidatesOlderSamples() throws Exception {
    assertEquals(0, gauge("state.available"));
    assertTrue(Double.isNaN(gauge("full.age.seconds")));
    assertTrue(Double.isNaN(gauge("binlog.unarchived.age.seconds")));
    state.updateStatus(
        Map.of("lastFullBackup", Map.of("createdAt", start.toString(), "sizeBytes", 1234)));
    advance(4);
    assertEquals(1, gauge("state.available"));
    assertEquals(4, gauge("full.age.seconds"));
    assertEquals(1234, gauge("full.size.bytes"));
    assertTrue(gauge("temp.free.bytes") > 0);
    advance(172801);
    assertEquals(1, gauge("full.overdue"));
    Files.writeString(dir.resolve("status.json"), "{bad");
    advance(172803);
    assertEquals(0, gauge("state.available"));
    assertTrue(Double.isNaN(gauge("full.age.seconds")));
    Files.delete(dir.resolve("status.json"));
    advance(172805);
    assertEquals(0, gauge("state.available"));
  }

  @Test
  void noGapIsInferredFromAnErrorAndGapAloneIsVisible() throws Exception {
    state.updateStatus(
        Map.of(
            "lastBinlogScanAt",
            start.toString(),
            "binlogTimingKnown",
            true,
            "oldestUnarchivedCommitAt",
            start.minusSeconds(17).toString(),
            "missingBinlogs",
            List.of()));
    assertEquals(17, gauge("binlog.unarchived.age.seconds"));
    assertEquals(1, gauge("binlog.scan.confirmed"));
    advance(121);
    assertEquals(1, gauge("binlog.scan.stale"));
    assertTrue(Double.isNaN(gauge("binlog.unarchived.age.seconds")));
    state.updateStatus(
        Map.of("lastBinlogArchiveError", "R2 inaccessible: secret", "operationId", "private-id"));
    advance(122);
    assertEquals(1, gauge("error.active", "task", "archive_binlogs"));
    assertEquals(0, gauge("binlog.missing.ranges"));
    state.updateStatus(
        BackupService.fields(
            "lastBinlogArchiveError", null, "missingBinlogs", List.of("1..4", "6..8")));
    advance(123);
    assertEquals(0, gauge("error.active", "task", "archive_binlogs"));
    assertEquals(start.plusSeconds(121).getEpochSecond(), gauge("last.error.timestamp.seconds"));
    assertEquals(2, gauge("binlog.missing.ranges"));
    registry
        .getMeters()
        .forEach(
            m -> {
              var tags = m.getId().getTags().toString();
              assertFalse(tags.contains("secret") || tags.contains("private-id"));
            });
  }

  @Test
  void scheduledFailureStopsTimerWhileQueuedAdminIsStillVisible() throws Exception {
    state.updateStatus(
        Map.of("operationStatus", "RUNNING", "operationStartedAt", start.toString()));
    assertThrows(
        IllegalStateException.class,
        () ->
            metrics.measure(
                "full_backup",
                true,
                () -> {
                  advance(7201);
                  assertEquals(7201, gauge("operation.running.seconds"));
                  assertEquals(7201, gauge("scheduled.running.seconds", "task", "full_backup"));
                  throw new IllegalStateException("offline");
                }));
    assertEquals(0, gauge("scheduled.running.seconds", "task", "full_backup"));
    assertEquals(
        1,
        registry
            .get("backup.job.duration")
            .tags("trigger", "scheduled", "task", "full_backup")
            .timer()
            .count());
  }

  @Test
  void onlyVerifiedSuccessAdvancesTheDrillTimestamp() throws Exception {
    state.saveDrill(Map.of("status", "PASS", "finishedAt", start.toString()));
    assertTrue(Double.isNaN(gauge("drill.last.success.timestamp.seconds")));
    assertEquals(1, gauge("drill.unverified"));
    state.saveDrill(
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
            start.toString()));
    advance(1);
    assertEquals(0, gauge("drill.unverified"));
    state.saveDrill(Map.of("status", "PARTIAL", "finishedAt", start.plusSeconds(1).toString()));
    advance(2);
    assertEquals(start.getEpochSecond(), gauge("drill.last.success.timestamp.seconds"));
    assertEquals(1, gauge("drill.unverified"));
  }
}
