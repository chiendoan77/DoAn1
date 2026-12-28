package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;

/** The existing manifest is the conditional ownership record for one dedicated bucket. */
record ArchiveGuard(
    String uuid,
    String first,
    String etag,
    Map<String, HeadObjectResponse> remote,
    Map<Path, String> pending) {
  static final String MANIFEST = "metadata/binlog-manifest.json";
  static final String SOURCE = "source-uuid";
  private static final String FIRST = "first-binlog";

  static ArchiveGuard open(
      R2Storage storage, S3Client client, BinlogSource source, ObjectMapper mapper, Instant now)
      throws IOException {
    String uuid = source.uuid();
    if (!storage.exists(client, MANIFEST)) {
      if (!storage.list(client, "").isEmpty()) throw uncertain();
      storage.writeManifest(
          client,
          mapper.writeValueAsBytes(manifest(now, List.of(), List.of())),
          Map.of(SOURCE, uuid, FIRST, source.firstName()),
          null);
    }
    var manifest = storage.head(client, MANIFEST);
    String first = manifest.metadata().get(FIRST);
    if (!uuid.equals(manifest.metadata().get(SOURCE))
        || first == null
        || !BackupService.BINLOG_NAME.matcher(first).matches()
        || first.compareTo(source.firstName()) > 0
        || manifest.eTag() == null
        || manifest.eTag().isBlank()) throw uncertain();
    for (var full : storage.list(client, "full/")) {
      if (!uuid.equals(storage.head(client, full.key()).metadata().get(SOURCE))) throw uncertain();
    }
    var remote = new TreeMap<String, HeadObjectResponse>();
    for (var item : storage.list(client, "binlogs/")) {
      String name = item.key().substring("binlogs/".length());
      var head = storage.head(client, item.key());
      if (!BackupService.BINLOG_NAME.matcher(name).matches()
          || name.compareTo(first) < 0
          || name.compareTo(source.active().getFileName().toString()) >= 0
          || !uuid.equals(head.metadata().get(SOURCE))
          || head.contentLength() == null
          || head.contentLength() < 4
          || head.lastModified() == null
          || !head.metadata().getOrDefault("sha256", "").matches("[a-fA-F0-9]{64}"))
        throw uncertain();
      remote.put(name, head);
    }
    // Finish all collision checks before sending even one new file.
    var pending = new TreeMap<Path, String>();
    for (Path file : source.closed()) {
      var head = remote.get(file.getFileName().toString());
      String hash = BackupService.sha256(file);
      if (head == null) pending.put(file, hash);
      else if (!hash.equalsIgnoreCase(head.metadata().get("sha256"))
          || head.contentLength() != Files.size(file))
        throw new IllegalStateException("BINLOG_NAME_CONFLICT " + file.getFileName());
    }
    return new ArchiveGuard(uuid, first, manifest.eTag(), remote, pending);
  }

  List<String> gaps(String active) {
    List<String> names = new ArrayList<>(remote.keySet());
    names.add(active);
    var missing = new ArrayList<String>();
    int start = Integer.parseInt(first.substring(10));
    int available = Integer.parseInt(names.getFirst().substring(10));
    if (available > start) missing.add(start + ".." + (available - 1));
    missing.addAll(BackupService.missingBinlogRanges(names));
    return missing;
  }

  Map<String, String> headers() {
    return Map.of(SOURCE, uuid, FIRST, first);
  }

  static Map<String, Object> manifest(
      Instant now, List<BackupService.BackupBinlog> archived, List<String> missing) {
    return Map.of("createdAt", now.toString(), "archived", archived, "missingSequences", missing);
  }

  private static IllegalStateException uncertain() {
    return new IllegalStateException(
        "SOURCE_HISTORY_UNCERTAIN. Giữ kho cũ chỉ đọc và dùng kho riêng đã duyệt cho nguồn mới.");
  }
}
