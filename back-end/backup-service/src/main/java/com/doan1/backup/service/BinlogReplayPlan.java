package com.doan1.backup.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** A verified prefix. A time lookup may also need a later file as evidence, never for replay. */
public record BinlogReplayPlan(
    String target,
    String stopFile,
    long stopPosition,
    String lastCommitUtc,
    long transactions,
    long serverId,
    String sourceUuid,
    List<Archive> archives) {
  public record Archive(
      String file, long sizeBytes, String sha256, String eTag, String version, String modified) {}

  public static void validateTarget(String target) {
    Target.parse(target);
  }

  record Target(String file, long position, Instant time) {
    private static final Pattern POSITION =
        Pattern.compile("(doan1-bin[.][0-9]{6}):([1-9][0-9]{0,9})");

    static Target parse(String value) {
      var position = POSITION.matcher(value);
      if (position.matches()) {
        long n = Long.parseLong(position.group(2));
        if (n >= 4 && n <= 0xffffffffL) return new Target(position.group(1), n, null);
      }
      try {
        return new Target(null, 0, OffsetDateTime.parse(value).toInstant());
      } catch (DateTimeParseException bad) {
        throw new IllegalArgumentException(
            "Expected ISO 8601 with offset or doan1-bin.NNNNNN:position.");
      }
    }

    String normalized() {
      return time == null ? file + ":" + position : time.toString();
    }
  }

  private static final DateTimeFormatter BACKUP_START =
      DateTimeFormatter.ofPattern("'doan1-full-'uuuuMMdd'T'HHmmssX", Locale.ROOT)
          .withResolverStyle(ResolverStyle.STRICT);

  static BinlogReplayPlan prepare(
      R2Storage storage,
      S3Client client,
      Path dir,
      BackupService.BackupMetadata backup,
      String requested,
      String sourceUuid)
      throws IOException {
    var target = Target.parse(requested);
    String first = backup.binlogStartFile();
    long start = backup.binlogStartPosition();
    // The worker names a dump just before mysqldump and records createdAt after compression.
    // These two bounds are not the snapshot time.
    Instant earliest;
    Instant created = OffsetDateTime.parse(backup.createdAt()).toInstant();
    try {
      earliest = OffsetDateTime.parse(backup.backupId(), BACKUP_START).toInstant();
    } catch (DateTimeParseException invalid) {
      throw new IllegalStateException("INVALID_BACKUP_START");
    }
    if (earliest.isAfter(created)) throw new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
    if (target.time() != null && target.time().isBefore(earliest))
      throw new IllegalStateException("TARGET_BEFORE_DUMP");
    if (first == null || !BackupService.BINLOG_NAME.matcher(first).matches() || start < 4)
      throw new IllegalStateException("MISSING_START_COORDINATES");
    if (target.file() != null
        && (target.file().compareTo(first) < 0
            || (target.file().equals(first) && target.position() <= start)))
      throw new IllegalStateException("TARGET_BEFORE_OR_AT_DUMP");
    var scanner = new BinlogScanner(target, earliest, created);
    var archives = new ArrayList<Archive>();
    String file = first;
    while (true) {
      String key = "binlogs/" + file;
      HeadObjectResponse head;
      try {
        head = storage.head(client, key);
        String uuid = head.metadata().get("source-uuid");
        if (!Objects.equals(uuid, sourceUuid)
            || (uuid != null
                && !uuid.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")))
          throw new IllegalStateException("SOURCE_HISTORY_UNCERTAIN");
        BinlogArchiveService.downloadVerified(storage, client, file, head, dir.resolve(file));
      } catch (S3Exception absent) {
        if (absent.statusCode() != 404) throw absent;
        String reason = archives.isEmpty() ? "MISSING_START" : "BINLOG_GAP_OR_UNPROVEN_TARGET";
        throw new IllegalStateException(
            reason
                + " "
                + file
                + " lastVerified="
                + scanner.lastVerified()
                + "; choose an earlier position or FULL_ONLY.");
      }
      archives.add(describe(file, head));
      String next =
          String.format(Locale.ROOT, "doan1-bin.%06d", Integer.parseInt(file.substring(10)) + 1);
      if (scanner.scan(dir.resolve(file), file.equals(first) ? start : 0, next)) break;
      if (file.equals(target.file()) || !BackupService.BINLOG_NAME.matcher(next).matches())
        throw new IllegalStateException(
            "UNPROVEN_STOP_BOUNDARY lastVerified=" + scanner.lastVerified());
      file = next;
    }
    return scanner.result(sourceUuid, List.copyOf(archives));
  }

  private static Archive describe(String file, HeadObjectResponse head) {
    return new Archive(
        file,
        head.contentLength(),
        head.metadata().get("sha256"),
        head.eTag(),
        head.versionId(),
        String.valueOf(head.lastModified()));
  }

  void requireCurrent(R2Storage storage, S3Client client) {
    for (var archive : archives) {
      var current = storage.head(client, "binlogs/" + archive.file());
      if (current.contentLength() == null
          || !archive.equals(describe(archive.file(), current))
          || !Objects.equals(sourceUuid, current.metadata().get("source-uuid")))
        throw new IllegalStateException("OBJECT_CHANGED");
    }
  }

  List<Path> replayFiles(Path dir) {
    return archives.stream()
        .map(Archive::file)
        .takeWhile(file -> file.compareTo(stopFile) <= 0)
        .map(dir::resolve)
        .toList();
  }
}
