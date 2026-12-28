package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

final class BinlogArchiveService {
  private final BackupStateStore stateStore;
  private final MysqlClient mysql;
  private final R2Storage r2;
  private final ObjectMapper objectMapper;
  private final BackupStateOperations state;
  private final BackupLogBuffer logs;
  private final Clock clock;
  private final Path directory;
  private final Map<String, Verified> verified = new HashMap<>();

  private record Verified(
      String uuid,
      String etag,
      String sha256,
      long length,
      Instant modified,
      BinlogWindow window) {}

  BinlogArchiveService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs,
      Clock clock) {
    this(stateStore, mysql, r2, objectMapper, state, logs, clock, Path.of("/var/lib/mysql"));
  }

  BinlogArchiveService(
      BackupStateStore stateStore,
      MysqlClient mysql,
      R2Storage r2,
      ObjectMapper objectMapper,
      BackupStateOperations state,
      BackupLogBuffer logs,
      Clock clock,
      Path directory) {
    this.directory = directory;
    this.stateStore = stateStore;
    this.mysql = mysql;
    this.r2 = r2;
    this.objectMapper = objectMapper;
    this.clock = clock;
    this.state = state;
    this.logs = logs;
  }

  List<BackupService.BackupBinlog> listBinlogs() {
    try (S3Client client = r2.openClient(true)) {
      return listBinlogObjects(client);
    } catch (S3Exception exception) {
      throw new IllegalStateException("Could not list archived binlogs.", exception);
    }
  }

  static void downloadVerified(
      R2Storage storage, S3Client client, String file, HeadObjectResponse head, Path local)
      throws IOException {
    String hash = head.metadata().get("sha256");
    if (hash == null || !hash.matches("[0-9a-fA-F]{64}"))
      throw new IllegalStateException("MISSING_BINLOG_SHA256 " + file);
    if (head.contentLength() == null
        || head.contentLength() < 4
        || head.contentLength() > 0xffffffffL)
      throw new IllegalStateException("BINLOG_SIZE_MISMATCH " + file);
    if (Files.getFileStore(local.getParent()).getUsableSpace() <= head.contentLength())
      throw new IllegalStateException("INSUFFICIENT_TEMP_SPACE");
    storage.download(client, "binlogs/" + file, local);
    if (Files.size(local) != head.contentLength())
      throw new IllegalStateException("BINLOG_SIZE_MISMATCH " + file);
    if (!BackupService.sha256(local).equalsIgnoreCase(hash))
      throw new IllegalStateException("BINLOG_SHA256_MISMATCH " + file);
  }

  void performBinlogArchive(boolean prepare) {
    try {
      r2.requireBackupBucket();
      var source = scan(prepare);
      if (!prepare) return;
      // FLUSH may purge expired files. First preserve every indexed, closed file and
      // confirm the active name has not changed while transferring to R2.
      state.updateStatus(Map.of("operationPhase", "ROTATING_BINLOG"));
      source.requireSameActive(BinlogSource.read(mysql, directory));
      mysql.executePrimarySql("FLUSH BINARY LOGS");
      state.updateStatus(
          Map.of(
              "lastBinlogRotationAt",
              clock.instant().toString(),
              "operationPhase",
              "ARCHIVING_BINLOG"));
      var after = scan(true);
      if (!source.uuid().equals(after.uuid()) || source.active().equals(after.active()))
        throw new IllegalStateException("BINLOG_ROTATION_UNCONFIRMED");
    } catch (Exception failure) {
      logs.append(
          BackupLogBuffer.Source.BINLOG,
          BackupLogBuffer.Level.FAIL,
          "Archive Binlog thất bại: "
              + BackupService.message(failure).replaceAll("[\\r\\n]+", " "));
      state.updateStatus(
          BackupService.fields(
              "archivePhase", "FAILED", "lastBinlogArchiveError", BackupService.message(failure)));
      throw BackupService.propagate("Binary log archive failed.", failure);
    }
  }

  private BinlogSource scan(boolean requireComplete) throws IOException {
    state.updateStatus(
        Map.of("archivePhase", "SCANNING", "lastBinlogScanAttemptAt", clock.instant().toString()));
    try (S3Client client = r2.openClient(false)) {
      var source = BinlogSource.read(mysql, directory);
      var guard = ArchiveGuard.open(r2, client, source, objectMapper, clock.instant());
      verified.keySet().retainAll(guard.remote().keySet());
      for (var entry : guard.pending().entrySet()) {
        Path file = entry.getKey();
        String name = file.getFileName().toString(), key = "binlogs/" + name;
        String hash = entry.getValue();
        r2.upload(
            client,
            key,
            file,
            "application/octet-stream",
            Map.of("sha256", hash, ArchiveGuard.SOURCE, source.uuid()));
        var head = r2.head(client, key);
        if (!hash.equals(head.metadata().get("sha256"))
            || !source.uuid().equals(head.metadata().get(ArchiveGuard.SOURCE))
            || head.contentLength() == null
            || head.contentLength() != Files.size(file))
          throw new IllegalStateException("BINLOG_UPLOAD_MISMATCH " + name);
        verified.remove(name);
        verify(client, source.uuid(), name, head);
        guard.remote().put(name, head);
        state.updateStatus(Map.of("lastBinlogUploadAt", clock.instant().toString()));
        logs.append(
            BackupLogBuffer.Source.BINLOG, BackupLogBuffer.Level.OK, "Đã archive Binlog " + name);
      }
      var archived = new ArrayList<BackupService.BackupBinlog>();
      var window = BinlogWindow.EMPTY;
      for (var entry : guard.remote().entrySet()) {
        var name = entry.getKey();
        var head = entry.getValue();
        window = window.followedBy(verify(client, source.uuid(), name, head));
        archived.add(
            new BackupService.BackupBinlog(
                name,
                head.metadata().get("sha256"),
                head.contentLength(),
                head.lastModified().toString()));
      }
      var current = BinlogSource.read(mysql, directory);
      source.requireSameActive(current);
      var observed = clock.instant();
      var active = BinlogWindow.inspect(current.active(), current.position(), true);
      var missing = guard.gaps(current.active().getFileName().toString());
      state.updateStatus(Map.of("missingBinlogs", missing));
      var manifest = ArchiveGuard.manifest(clock.instant(), archived, missing);
      r2.writeManifest(
          client, objectMapper.writeValueAsBytes(manifest), guard.headers(), guard.etag());
      state.audit(
          "worker",
          "archive_binlogs",
          "success",
          Map.of("newFiles", guard.pending().size(), "missingSequences", missing));
      boolean known =
          missing.isEmpty()
              && window.followedBy(active).known()
              && (window.last() == null || !window.last().isAfter(observed))
              && (active.last() == null || !active.last().isAfter(observed));
      state.updateStatus(
          BackupService.fields(
              "archivePhase",
              "COMPLETE",
              "lastBinlogArchive",
              manifest,
              "lastBinlogArchiveError",
              null,
              "lastBinlogScanAt",
              observed.toString(),
              "binlogTimingKnown",
              known,
              "lastBinlogRotationAt",
              timestamp(window.rotation()),
              "lastVerifiedCommitAt",
              missing.isEmpty()
                      && window.known()
                      && (window.last() == null || !window.last().isAfter(observed))
                  ? timestamp(window.last())
                  : null,
              "oldestUnarchivedCommitAt",
              known ? timestamp(active.first()) : null));
      if (requireComplete && !missing.isEmpty()) throw new IllegalStateException("BINLOG_GAP");
      if (requireComplete && !known) throw new IllegalStateException("BINLOG_TIMING_UNVERIFIED");
      return current;
    }
  }

  private static String timestamp(Instant value) {
    return value == null ? null : value.toString();
  }

  private BinlogWindow verify(S3Client client, String uuid, String name, HeadObjectResponse head)
      throws IOException {
    var old = verified.get(name);
    String hash = head.metadata().get("sha256");
    if (old != null
        && head.eTag() != null
        && head.eTag().equals(old.etag())
        && uuid.equals(old.uuid())
        && hash.equals(old.sha256())
        && head.contentLength() == old.length()
        && old.modified().equals(head.lastModified())) return old.window();
    try (var workspace = BackupWorkspace.create(stateStore.workDir())) {
      Path copy = workspace.directory().resolve(name);
      downloadVerified(r2, client, name, head, copy);
      var window = BinlogWindow.inspect(copy, head.contentLength(), false);
      verified.put(
          name,
          new Verified(uuid, head.eTag(), hash, head.contentLength(), head.lastModified(), window));
      return window;
    }
  }

  List<BackupService.BackupBinlog> listBinlogObjects(S3Client client) {
    List<BackupService.BackupBinlog> entries = new ArrayList<>();
    for (S3Object object : r2.list(client, "binlogs/")) {
      String file = object.key().replaceFirst("^binlogs/", "");
      if (!object.key().startsWith("binlogs/")
          || !BackupService.BINLOG_NAME.matcher(file).matches()) {
        throw new IllegalStateException("R2 contains an invalid binlog name.");
      }
      String checksum = r2.head(client, object.key()).metadata().get("sha256");
      if (checksum == null || !checksum.matches("[a-fA-F0-9]{64}") || object.size() <= 0) {
        throw new IllegalStateException("Archived binlog is missing integrity metadata: " + file);
      }
      entries.add(
          new BackupService.BackupBinlog(
              file, checksum, object.size(), object.lastModified().toString()));
    }
    entries.sort(Comparator.comparing(BackupService.BackupBinlog::file));
    return entries;
  }
}
