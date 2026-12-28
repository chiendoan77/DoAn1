package com.doan1.backup.service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;
import org.springframework.stereotype.Component;

/** Local state only. Scraping must never wait for R2 or acquire the backup worker lock. */
@Component
final class BackupMetrics {
  private final BackupStateStore store;
  private final Clock clock;
  private final MeterRegistry registry;
  private final Map<String, Instant> scheduled = new ConcurrentHashMap<>();
  private long sampledAt = Long.MIN_VALUE;
  private Map<String, Object> snapshot = Map.of();

  BackupMetrics(BackupStateStore store, Clock clock, MeterRegistry registry) {
    this.store = store;
    this.clock = clock;
    this.registry = registry;
    gauge("backup.state.available", s -> flag(s.get("stateAvailable")));
    gauge("backup.full.age.seconds", s -> number(s.get("fullBackupAgeSeconds")));
    gauge("backup.full.overdue", s -> flag(s.get("fullBackupOverdue")));
    gauge(
        "backup.full.size.bytes",
        s ->
            s.get("lastFullBackup") instanceof Map<?, ?> full
                ? number(full.get("sizeBytes"))
                : Double.NaN);
    gauge("backup.binlog.scan.age.seconds", s -> number(s.get("binlogScanAgeSeconds")));
    gauge("backup.binlog.scan.confirmed", s -> flag(s.get("scanConfirmed")));
    gauge("backup.binlog.scan.stale", s -> flag("STALE".equals(s.get("binlogHealth"))));
    gauge("backup.binlog.timing.unknown", s -> flag("UNKNOWN".equals(s.get("binlogHealth"))));
    gauge("backup.binlog.unarchived.age.seconds", s -> number(s.get("unarchivedAgeSeconds")));
    gauge(
        "backup.binlog.missing.ranges",
        s -> s.get("missingBinlogs") instanceof List<?> gaps ? gaps.size() : Double.NaN);
    gauge("backup.temp.free.bytes", s -> number(s.get("tempFreeBytes")));
    gauge("backup.last.error.timestamp.seconds", s -> epoch(s.get("lastBackupErrorAt")));
    gauge(
        "backup.drill.last.success.timestamp.seconds", s -> epoch(s.get("lastSuccessfulDrillAt")));
    gauge(
        "backup.drill.unverified",
        s ->
            flag(
                s.get("lastDrill") instanceof Map<?, ?> drill
                    && !BackupStateStore.verifiedDrill(drill)));
    gauge(
        "backup.operation.running.seconds",
        s ->
            "RUNNING".equals(s.get("operationStatus"))
                ? number(s.get("operationDurationMs")) / 1000
                : 0);
    Map.of(
            "full_backup",
            "lastFullBackupError",
            "archive_binlogs",
            "lastBinlogArchiveError",
            "restore_recovery",
            "lastRestoreError",
            "admin",
            "operationError")
        .forEach(
            (task, key) ->
                gauge(
                    "backup.error.active",
                    s ->
                        flag(
                            s.get(key) != null
                                || ("admin".equals(task)
                                    && "FAILED".equals(s.get("operationStatus")))),
                    "task",
                    task));
    for (String task : List.of("full_backup", "archive_binlogs")) {
      Gauge.builder("backup.scheduled.running.seconds", this, m -> m.runningSeconds(task))
          .tag("task", task)
          .register(registry);
    }
  }

  private void gauge(String name, ToDoubleFunction<Map<String, Object>> value, String... tags) {
    Gauge.builder(name, this, m -> value.applyAsDouble(m.sample())).tags(tags).register(registry);
  }

  // Share one local read across the gauges in a scrape. A missing or unreadable state must
  // invalidate the previous sample even when the HTTP endpoint remains healthy.
  private synchronized Map<String, Object> sample() {
    long now = clock.millis();
    if (now >= sampledAt && now < sampledAt + 1000) return snapshot;
    try {
      snapshot = store.operationalStatus();
    } catch (IOException | RuntimeException unreadable) {
      snapshot = Map.of("stateAvailable", false);
    }
    sampledAt = now;
    return snapshot;
  }

  void measure(String task, boolean automatic, Runnable action) {
    if (automatic) scheduled.put(task, clock.instant());
    var sample = Timer.start(registry);
    try {
      action.run();
    } finally {
      if (automatic) scheduled.remove(task);
      sample.stop(
          Timer.builder("backup.job.duration")
              .tags("task", task, "trigger", automatic ? "scheduled" : "admin")
              .publishPercentileHistogram()
              .maximumExpectedValue(Duration.ofHours(2))
              .register(registry));
    }
  }

  private double runningSeconds(String task) {
    var start = scheduled.get(task);
    return start == null ? 0 : Math.max(0, Duration.between(start, clock.instant()).toSeconds());
  }

  private static double number(Object value) {
    return value instanceof Number numeric ? numeric.doubleValue() : Double.NaN;
  }

  private static double flag(Object value) {
    return Boolean.TRUE.equals(value) ? 1 : 0;
  }

  private static double epoch(Object value) {
    try {
      return value instanceof String text ? Instant.parse(text).getEpochSecond() : Double.NaN;
    } catch (DateTimeParseException invalid) {
      return Double.NaN;
    }
  }
}
