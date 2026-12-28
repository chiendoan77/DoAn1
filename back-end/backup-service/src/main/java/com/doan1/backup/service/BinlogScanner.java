package com.doan1.backup.service;

import static com.doan1.backup.service.BinlogEvent.invalid;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Accept only the standalone MySQL 8 ROW/anonymous-GTID history used by this project. */
final class BinlogScanner {
  private static final int FORMAT = 15, PREVIOUS_GTIDS = 35, ANONYMOUS_GTID = 34, ROTATE = 4;
  private static final int QUERY = 2,
      TABLE_MAP = 19,
      WRITE = 30,
      UPDATE = 31,
      DELETE = 32,
      XID = 16;
  private static final String NAME = "(?:[a-zA-Z0-9_]+|`[a-zA-Z0-9_]+`)";
  // Only single-schema DDL with no expressions, external references or inventory changes.
  private static final Pattern DDL =
      Pattern.compile(
          "(?:TRUNCATE (?:TABLE )?"
              + NAME
              + "|ALTER TABLE "
              + NAME
              + " ADD (?:COLUMN )?"
              + NAME
              + " (?:INT|BIGINT|TINYINT|DATE|DATETIME|VARCHAR[(][0-9]{1,5}[)])(?: NULL)?"
              + "|CREATE (?:UNIQUE )?INDEX "
              + NAME
              + " ON "
              + NAME
              + " ?[(]"
              + NAME
              + "(?:, ?"
              + NAME
              + ")*[)]"
              + "|DROP INDEX "
              + NAME
              + " ON "
              + NAME
              + ")",
          Pattern.CASE_INSENSITIVE);

  private final BinlogReplayPlan.Target target;
  private final Instant backupStarted;
  private final Instant backupCreated;
  private final byte[] scratch = new byte[65536];
  private final Set<Long> tables = new HashSet<>();
  private long serverId, transactions, stopPosition, rotationTime;
  private String stopFile;
  private Instant lastCommit, previous;
  private boolean began, changed;

  BinlogScanner(BinlogReplayPlan.Target target, Instant backupStarted, Instant backupCreated) {
    this.target = target;
    this.backupStarted = backupStarted;
    this.backupCreated = backupCreated;
  }

  boolean scan(Path path, long start, String next) throws IOException {
    String file = path.getFileName().toString();
    long size = Files.size(path);
    try (var in = new BufferedInputStream(Files.newInputStream(path))) {
      if (!Arrays.equals(in.readNBytes(4), new byte[] {(byte) 254, 98, 105, 110})) throw invalid();
      var format = BinlogEvent.read(in, 4, size, scratch);
      if (format.type() != FORMAT
          || format.number(0, 2) != 4
          || !format.text(2, 4).equals("8.0.")
          || format.number(56, 1) != 19
          || format.number(format.size() - 1, 1) != 1) throw invalid();
      if (serverId == 0) serverId = format.server();
      if (serverId == 0
          || format.server() != serverId
          || (start == 0 && (format.number(52, 4) != 0 || format.timestamp() != rotationTime))
          || (start != 0 && Instant.ofEpochSecond(format.timestamp()).isAfter(backupCreated)))
        throw history();
      var prev = BinlogEvent.read(in, format.end(), size, scratch);
      if (prev.type() != PREVIOUS_GTIDS
          || prev.server() != serverId
          || prev.size() != 8
          || prev.number(0, 8) != 0) throw history();

      long cursor = prev.end(), sequence = 0;
      if (start != 0 && (start < cursor || start >= size)) throw boundary();
      while (cursor < size) {
        var event = BinlogEvent.read(in, cursor, size, scratch);
        if (event.server() != serverId) throw history();
        if (event.type() == ROTATE) {
          if (event.end() != size
              || event.number(0, 8) != 4
              || !event.text(8, event.size() - 8).equals(next)
              || cursor < start) throw history();
          rotationTime = event.timestamp();
          if (rotationTime < backupStarted.getEpochSecond()
              || (previous != null && rotationTime < previous.getEpochSecond())) throw history();
          return false;
        }
        if (event.type() != ANONYMOUS_GTID || event.number(34, 8) != ++sequence) throw history();
        long end = event.transactionEnd();
        if (end > size) throw invalid();
        long micros = event.commitMicros();
        Instant commit = Instant.ofEpochSecond(micros / 1_000_000, (micros % 1_000_000) * 1000);
        if (previous != null && commit.isBefore(previous)) throw history();
        previous = commit;
        boolean included = cursor >= start;
        if (included && commit.isBefore(backupStarted)) throw history();
        if (!included && end > start) throw boundary();
        if (!included && commit.isAfter(backupCreated)) throw history();
        if (included && file.equals(target.file()) && end > target.position()) throw boundary();

        // The first later transaction proves a time cutoff but is never replayed.
        boolean later = included && beyondTime(commit);
        long pos = event.end();
        began = false;
        changed = false;
        tables.clear();
        while (pos < end) {
          var part = BinlogEvent.read(in, pos, size, scratch);
          if (part.server() != serverId || part.end() > end) throw history();
          if (included && !later) checkEvent(part, part.end() == end);
          if (part.end() == end && part.type() != XID && part.type() != QUERY) throw boundary();
          pos = part.end();
        }
        if (later) {
          if (transactions == 0)
            throw new IllegalStateException("TARGET_BEFORE_FIRST_COMMIT. Choose FULL_ONLY.");
          return true;
        }
        if (included) {
          if (target.time() != null
              && lastCommit != null
              && sameTick(commit)
              && sameTick(lastCommit))
            throw new IllegalStateException(
                "AMBIGUOUS_SECOND. Choose a verified position: "
                    + stopFile
                    + ":"
                    + stopPosition
                    + " or "
                    + file
                    + ":"
                    + end);
          transactions++;
          stopFile = file;
          stopPosition = end;
          lastCommit = commit;
          if (file.equals(target.file()) && end == target.position()) return true;
        }
        cursor = end;
      }
      throw new IllegalStateException("UNPROVEN_BINLOG_TAIL lastVerified=" + lastVerified());
    }
  }

  private boolean sameTick(Instant value) {
    Instant time = target.time();
    return time.getNano() == 0
        ? value.getEpochSecond() == time.getEpochSecond()
        : value.equals(time);
  }

  private boolean beyondTime(Instant commit) {
    Instant time = target.time();
    return time != null && commit.isAfter(time) && !sameTick(commit);
  }

  private void checkEvent(BinlogEvent event, boolean last) {
    switch (event.type()) {
      case QUERY -> {
        int dbLength = (int) event.number(8, 1);
        int offset = 13 + (int) event.number(11, 2);
        String db = event.text(offset, dbLength);
        int sqlAt = offset + dbLength + 1;
        if (event.number(sqlAt - 1, 1) != 0 || event.number(9, 2) != 0 || began) throw invalid();
        String sql = event.text(sqlAt, event.size() - sqlAt);
        if (!last && sql.equals("BEGIN")) {
          if (!db.isEmpty() && !BackupService.DATABASES.contains(db)) throw scope();
          began = true;
        } else if (!last || !BackupService.DATABASES.contains(db) || !DDL.matcher(sql).matches()) {
          throw scope();
        }
      }
      case TABLE_MAP -> {
        int length = (int) event.number(8, 1);
        if (!began
            || last
            || event.number(9 + length, 1) != 0
            || !BackupService.DATABASES.contains(event.text(9, length))) throw scope();
        tables.add(event.number(0, 6));
      }
      case WRITE, UPDATE, DELETE -> {
        if (!began || last || !tables.contains(event.number(0, 6))) throw scope();
        changed = true;
        if ((event.number(6, 2) & 1) != 0) tables.clear();
      }
      case XID -> {
        if (!last || !changed || event.size() != 8 || !tables.isEmpty()) throw boundary();
      }
      default -> throw scope();
    }
  }

  String lastVerified() {
    return stopFile == null ? "snapshot" : stopFile + ":" + stopPosition + "@" + lastCommit;
  }

  BinlogReplayPlan result(String sourceUuid, List<BinlogReplayPlan.Archive> archives) {
    return new BinlogReplayPlan(
        target.normalized(),
        stopFile,
        stopPosition,
        lastCommit.toString(),
        transactions,
        serverId,
        sourceUuid,
        archives);
  }

  private static IllegalStateException history() {
    return new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
  }

  private static IllegalStateException scope() {
    return new IllegalStateException("UNSUPPORTED_EVENT_OR_SCHEMA_SCOPE");
  }

  private static IllegalStateException boundary() {
    return new IllegalStateException("INVALID_TRANSACTION_BOUNDARY");
  }
}
