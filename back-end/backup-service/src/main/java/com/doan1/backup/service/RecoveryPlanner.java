package com.doan1.backup.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.regex.Pattern;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** Builds a deterministic approval from the exact R2 bytes, without a worker or primary. */
public final class RecoveryPlanner {
  private static final ObjectMapper JSON =
      new ObjectMapper()
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
  private static final Pattern USE = Pattern.compile("USE `([a-z0-9_]+)`;");
  private static final Pattern TABLE = Pattern.compile("CREATE TABLE `([a-zA-Z0-9_]+)` .*");
  static final Map<String, String> IMPORTANT =
      Map.of(
          "doan1_identity",
          "accounts",
          "doan1_profile",
          "provider_profiles",
          "doan1_catalog",
          "service_packages",
          "doan1_booking",
          "bookings",
          "doan1_notification",
          "notifications",
          "doan1_review",
          "reviews");
  private final R2Storage storage;
  private final Path work;

  public RecoveryPlanner(R2Storage storage, Path work) {
    this.storage = storage;
    this.work = work;
  }

  public record Entry(String backupId, String status, String createdAt, long sizeBytes) {}

  public record Plan(
      String planId,
      String mode,
      String project,
      String targetUuid,
      String bucket,
      String backupId,
      String createdAt,
      String sha256,
      long sizeBytes,
      String binlogStartFile,
      long binlogStartPosition,
      List<String> databases,
      List<String> tables,
      List<String> files,
      BinlogReplayPlan replay,
      String warning) {}

  public static final class Prepared implements AutoCloseable {
    private final Plan plan;
    private final Path directory;

    private Prepared(Plan plan, Path directory) {
      this.plan = plan;
      this.directory = directory;
    }

    public Plan plan() {
      return plan;
    }

    Path sql() {
      return directory.resolve("full.sql");
    }

    @Override
    public void close() {
      cleanup(directory);
    }
  }

  private static void cleanup(Path directory) {
    try (var files = Files.list(directory)) {
      files.forEach(BackupService::deleteAfterFailure);
    } catch (IOException unavailable) {
      // The CLI also runs in a disposable container.
    }
    BackupService.deleteAfterFailure(directory);
  }

  public List<Entry> list() throws IOException {
    List<Entry> result = new ArrayList<>();
    Path temp = Files.createTempFile(work, "catalog-", ".json");
    try (S3Client client = storage.openClient(true)) {
      for (var item : storage.list(client, "metadata/")) {
        String key = item.key();
        if (!key.endsWith(".json") || key.equals("metadata/binlog-manifest.json")) continue;
        String id = key.substring("metadata/".length(), key.length() - 5);
        if (!BackupService.BACKUP_ID.matcher(id).matches()) {
          result.add(new Entry(null, "INVALID_KEY", null, 0));
          continue;
        }
        try {
          var metadata = readMetadata(client, id, temp, storage.head(client, key));
          result.add(new Entry(id, "AVAILABLE", metadata.createdAt(), metadata.sizeBytes()));
        } catch (InvalidMetadata bad) {
          result.add(new Entry(id, bad.getMessage(), null, 0));
        } catch (S3Exception unavailable) {
          if (unavailable.statusCode() != 404) throw unavailable;
          result.add(new Entry(id, "UNAVAILABLE", null, 0));
        }
      }
      return result;
    } finally {
      BackupService.deleteAfterFailure(temp);
    }
  }

  public Prepared prepare(String id, String project, String uuid) throws IOException {
    return prepare(id, project, uuid, null);
  }

  public Prepared prepare(String id, String project, String uuid, String target)
      throws IOException {
    if (!BackupService.BACKUP_ID.matcher(id).matches()) {
      throw new IllegalArgumentException("Invalid backup ID.");
    }
    Path dir = Files.createTempDirectory(work, "recovery-");
    try (S3Client client = storage.openClient(true)) {
      Path meta = dir.resolve("metadata.json");
      Path archive = dir.resolve("archive.gz");
      Path sql = dir.resolve("full.sql");
      var metaHead = storage.head(client, "metadata/" + id + ".json");
      var m = readMetadata(client, id, meta, metaHead);
      String key = "full/" + id + ".sql.gz";
      var head = storage.head(client, key);
      if (head.contentLength() == null || head.contentLength() != m.sizeBytes()) {
        throw new IllegalStateException("ARCHIVE_SIZE_MISMATCH");
      }
      if (Files.getFileStore(dir).getUsableSpace() <= m.sizeBytes()) {
        throw new IllegalStateException("INSUFFICIENT_TEMP_SPACE");
      }
      BackupRestoreService.downloadArchive(storage, client, m, archive);
      if (Files.size(archive) != m.sizeBytes())
        throw new IllegalStateException("ARCHIVE_SIZE_MISMATCH");
      try {
        BackupRestoreService.unpack(archive, sql);
      } catch (IOException error) {
        throw new IllegalStateException("INVALID_GZIP_OR_INSUFFICIENT_SPACE", error);
      }
      List<String> tables = inventory(sql);
      var files = new ArrayList<>(List.of("metadata/" + id + ".json", key));
      String mode = target == null ? "FULL_ONLY" : "PITR";
      BinlogReplayPlan replay = null;
      if (target != null) {
        BackupRestoreService.verifyDumpCoordinates(sql, m);
        replay =
            BinlogReplayPlan.prepare(
                storage, client, dir, m, target, head.metadata().get("source-uuid"));
        replay.archives().forEach(a -> files.add("binlogs/" + a.file()));
        MysqlClient.appendReplay(sql, m.binlogStartPosition(), replay);
        replay.requireCurrent(storage, client);
      }
      requireUnchanged(head, storage.head(client, key));
      requireUnchanged(metaHead, storage.head(client, "metadata/" + id + ".json"));
      String planId =
          fingerprint(
              mode,
              JSON.writeValueAsString(replay),
              project,
              uuid,
              storage.origin(),
              storage.bucket(),
              id,
              BackupService.sha256(meta),
              metaHead.eTag(),
              String.valueOf(metaHead.lastModified()),
              metaHead.versionId(),
              m.sha256(),
              head.eTag(),
              String.valueOf(head.lastModified()),
              head.versionId());
      return new Prepared(
          new Plan(
              planId,
              mode,
              project,
              uuid,
              storage.bucket(),
              id,
              m.createdAt(),
              m.sha256(),
              m.sizeBytes(),
              m.binlogStartFile(),
              m.binlogStartPosition(),
              BackupService.DATABASES,
              tables,
              List.copyOf(files),
              replay,
              replay == null
                  ? "Dump snapshot only. createdAt is metadata time. Later transactions are not restored. Verify provenance independently."
                  : "Only committed events through the verified stop are applied. The lost active log and later changes are unknown. Verify provenance independently."
                      + (replay.sourceUuid() == null
                          ? " Legacy archive without source UUID. Confirm source history independently."
                          : "")),
          dir);
    } catch (IOException | RuntimeException failed) {
      cleanup(dir);
      throw failed;
    }
  }

  private static void requireUnchanged(HeadObjectResponse original, HeadObjectResponse current) {
    if (!Objects.equals(original.eTag(), current.eTag())
        || !Objects.equals(original.versionId(), current.versionId())
        || !Objects.equals(original.lastModified(), current.lastModified())
        || !Objects.equals(original.contentLength(), current.contentLength())
        || !original.metadata().equals(current.metadata())) {
      throw new IllegalStateException("OBJECT_CHANGED");
    }
  }

  private static final class InvalidMetadata extends IllegalStateException {
    InvalidMetadata(String reason) {
      super(reason);
    }
  }

  private BackupService.BackupMetadata readMetadata(
      S3Client client, String id, Path path, HeadObjectResponse head) throws IOException {
    String key = "metadata/" + id + ".json";
    if (head.contentLength() == null
        || head.contentLength() <= 0
        || head.contentLength() > 1024 * 1024) throw new InvalidMetadata("INVALID");
    storage.download(client, key, path);
    if (Files.size(path) != head.contentLength()) throw new InvalidMetadata("INVALID");
    try {
      var node = JSON.readTree(path.toFile());
      if (!node.isObject()) throw new InvalidMetadata("INVALID");
      for (String field :
          List.of("schemaVersion", "backupId", "createdAt", "sizeBytes", "sha256", "databases")) {
        if (!node.hasNonNull(field)) throw new InvalidMetadata("LEGACY_INCOMPLETE");
      }
      if (!node.get("schemaVersion").isIntegralNumber()
          || !node.get("sizeBytes").isIntegralNumber()) throw new InvalidMetadata("INVALID");
      if (node.get("schemaVersion").asLong() != 1) throw new InvalidMetadata("UNSUPPORTED_VERSION");
      if (!node.get("sha256").isTextual()
          || (node.hasNonNull("binlogStartPosition")
              && !node.get("binlogStartPosition").isIntegralNumber()))
        throw new InvalidMetadata("INVALID");
      var m = JSON.treeToValue(node, BackupService.BackupMetadata.class);
      if (!id.equals(m.backupId())
          || !m.sha256().matches("[a-fA-F0-9]{64}")
          || m.sizeBytes() <= 0
          || m.databases().size() != BackupService.DATABASES.size()
          || !m.databases().containsAll(BackupService.DATABASES)
          || (m.binlogStartFile() != null
              && !BackupService.BINLOG_NAME.matcher(m.binlogStartFile()).matches())
          || m.binlogStartPosition() < 0) throw new InvalidMetadata("INVALID");
      OffsetDateTime.parse(m.createdAt());
      return m;
    } catch (JsonProcessingException
        | java.io.CharConversionException
        | java.time.DateTimeException invalid) {
      throw new InvalidMetadata("INVALID");
    }
  }

  // Inspect the schema inventory of the project's mysqldump format. SQL permissions
  // are enforced separately by the limited import account, not by this parser.
  static List<String> inventory(Path sql) throws IOException {
    TreeSet<String> tables = new TreeSet<>();
    String schema = null;
    boolean complete = false;
    try (var reader = Files.newBufferedReader(sql, StandardCharsets.ISO_8859_1)) {
      for (String line; (line = reader.readLine()) != null; ) {
        if (line.isBlank()) continue;
        complete = line.startsWith("-- Dump completed on ");
        if (line.startsWith("USE ")) {
          var use = USE.matcher(line);
          if (!use.matches() || !BackupService.DATABASES.contains(use.group(1)))
            throw new IllegalStateException("UNEXPECTED_SCHEMA");
          schema = use.group(1);
        } else if (line.startsWith("CREATE TABLE ")) {
          var create = TABLE.matcher(line);
          if (schema == null || !create.matches() || !tables.add(schema + "." + create.group(1)))
            throw new IllegalStateException("INVALID_TABLE_INVENTORY");
        }
      }
    }
    for (String db : BackupService.DATABASES) {
      if (!complete
          || !tables.contains(db + ".flyway_schema_history")
          || !tables.contains(db + "." + IMPORTANT.get(db)))
        throw new IllegalStateException("INCOMPLETE_DUMP");
    }
    return List.copyOf(tables);
  }

  private static String fingerprint(String... fields) throws IOException {
    try {
      return HexFormat.of()
          .formatHex(MessageDigest.getInstance("SHA-256").digest(JSON.writeValueAsBytes(fields)));
    } catch (NoSuchAlgorithmException impossible) {
      throw new AssertionError(impossible);
    }
  }
}
