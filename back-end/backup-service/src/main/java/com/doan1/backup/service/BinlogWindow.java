package com.doan1.backup.service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Observed transaction bounds, not a claim that a specific dump is replayable. */
record BinlogWindow(Instant first, Instant last, Instant rotation, boolean known) {
  static final BinlogWindow EMPTY = new BinlogWindow(null, null, null, true);
  static final BinlogWindow UNKNOWN = new BinlogWindow(null, null, null, false);

  static BinlogWindow inspect(Path file, long length, boolean active) throws IOException {
    byte[] scratch = new byte[65536];
    try (var in = new BufferedInputStream(Files.newInputStream(file))) {
      if (!Arrays.equals(in.readNBytes(4), new byte[] {(byte) 254, 98, 105, 110})) return UNKNOWN;
      var format = BinlogEvent.read(in, 4, length, scratch, active);
      if (format.type() != 15
          || format.number(0, 2) != 4
          || !format.text(2, 4).equals("8.0.")
          || format.number(56, 1) != 19
          || format.number(format.size() - 1, 1) != 1) return UNKNOWN;
      var prev = BinlogEvent.read(in, format.end(), length, scratch);
      if (prev.type() != 35
          || prev.size() != 8
          || prev.number(0, 8) != 0
          || prev.server() != format.server()) return UNKNOWN;
      Instant first = null, last = null;
      long cursor = prev.end();
      while (cursor < length) {
        var event = BinlogEvent.read(in, cursor, length, scratch);
        if (event.server() != format.server()) return UNKNOWN;
        if (!active && event.end() == length && (event.type() == 4 || event.type() == 3)) {
          Instant rotation = event.type() == 4 ? Instant.ofEpochSecond(event.timestamp()) : null;
          if (rotation != null && last != null && rotation.getEpochSecond() < last.getEpochSecond())
            return UNKNOWN;
          return new BinlogWindow(first, last, rotation, true);
        }
        if (event.type() != 34) return UNKNOWN;
        long end = event.transactionEnd(), micros = event.commitMicros();
        var commit = Instant.ofEpochSecond(micros / 1_000_000, (micros % 1_000_000) * 1000);
        if (end > length || last != null && commit.isBefore(last)) return UNKNOWN;
        cursor = event.end();
        while (cursor < end) {
          var part = BinlogEvent.read(in, cursor, end, scratch);
          if (part.server() != format.server()
              || (part.end() == end && part.type() != 16 && part.type() != 2)) return UNKNOWN;
          cursor = part.end();
        }
        if (first == null) first = commit;
        last = commit;
      }
      return active ? new BinlogWindow(first, last, null, true) : UNKNOWN;
    } catch (IllegalStateException unsupported) {
      // Preserve opaque, checksummed closed files even when timing cannot be established.
      return UNKNOWN;
    }
  }

  BinlogWindow followedBy(BinlogWindow next) {
    if (!known || !next.known || last != null && next.first != null && next.first.isBefore(last))
      return UNKNOWN;
    return new BinlogWindow(
        first == null ? next.first : first,
        next.last == null ? last : next.last,
        next.rotation == null ? rotation : next.rotation,
        true);
  }

  static void describe(Map<String, Object> status, Instant now, long delaySeconds) {
    Long age = age(status.get("lastBinlogScanAt"), now);
    Long pending = age(status.get("oldestUnarchivedCommitAt"), now);
    boolean gaps = status.get("missingBinlogs") instanceof List<?> files && !files.isEmpty();
    String health;
    if (gaps) health = "GAP";
    else if (status.get("lastBinlogArchiveError") != null) health = "ERROR";
    else if (age == null) health = "UNKNOWN";
    else if (age > 2 * Math.max(30, delaySeconds)) health = "STALE";
    else if (!Boolean.TRUE.equals(status.get("binlogTimingKnown"))) health = "UNKNOWN";
    else if (status.get("oldestUnarchivedCommitAt") == null) health = "IDLE";
    else health = pending == null ? "UNKNOWN" : "PENDING";
    status.put("binlogHealth", health);
    status.put("binlogScanAgeSeconds", age);
    status.put("unarchivedAgeSeconds", "PENDING".equals(health) ? pending : null);
  }

  private static Long age(Object value, Instant now) {
    if (!(value instanceof String text)) return null;
    try {
      Instant then = Instant.parse(text);
      return then.isAfter(now) ? null : Duration.between(then, now).getSeconds();
    } catch (java.time.format.DateTimeParseException invalid) {
      return null;
    }
  }
}
