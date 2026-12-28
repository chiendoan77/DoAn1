package com.doan1.backup.service;

import static com.doan1.backup.service.BinlogArchiveServiceTests.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.*;
import software.amazon.awssdk.services.s3.model.S3Exception;

class R2StorageTests {
  @TempDir Path root;
  final R2TestBucket bucket = new R2TestBucket();
  final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  final ObjectMapper mapper = new ObjectMapper();
  final MysqlClient mysql = mock(MysqlClient.class);
  final BackupLogBuffer logs = new BackupLogBuffer(clock);

  BackupProperties config(Path state, String reader, String secret) {
    return new BackupProperties(
        state,
        new BackupProperties.Mysql("mysql", 3306, "backup", "fixture-db-secret"),
        new BackupProperties.Recovery("mysql-recovery", 3306, "fixture-recovery-secret"),
        new BackupProperties.R2(
            "",
            "writer",
            "fixture-writer-secret",
            reader,
            secret,
            "fixture",
            "https://fixture.invalid",
            "auto"),
        null);
  }

  R2Storage storage(BackupProperties p) {
    return new R2Storage(p, "profile-images") {
      @Override
      S3ClientBuilder clientBuilder() {
        return S3Client.builder().httpClient(bucket);
      }
    };
  }

  @Test
  void overlappingImageBucketStopsBeforeDumpOrRotationButAllowsRecoveryReads() throws Exception {
    var p = config(root, "reader-one", "read-secret");
    var state = new BackupStateStore(mapper, p, clock);
    state.initialize();
    var operations = new BackupStateOperations(state);
    for (String imageBucket : List.of("fixture", " FIXTURE ")) {
      var store =
          new R2Storage(p, imageBucket) {
            @Override
            S3ClientBuilder clientBuilder() {
              return S3Client.builder().httpClient(bucket);
            }
          };
      var archive =
          new BinlogArchiveService(state, mysql, store, mapper, operations, logs, clock, root);
      assertEquals(List.of("R2_IMAGE_BUCKET_CONFLICT"), store.warnings());
      var full = new FullBackupService(state, mysql, store, mapper, operations, logs, clock, root);
      assertThrows(IllegalStateException.class, () -> store.openClient(false));
      assertThrows(IllegalStateException.class, full::performFullBackup);
      assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
      assertEquals(
          "R2_IMAGE_BUCKET_CONFLICT", state.operationalStatus().get("lastBinlogArchiveError"));
      verifyNoInteractions(mysql);
      try (var reader = store.openClient(true)) {
        assertTrue(store.list(reader, "metadata/").isEmpty());
      }
    }
    assertEquals(2, bucket.requests);
  }

  @Test
  void neverEchoCredentialsOrAcceptUnsafeEndpointOrIncompleteKeys() {
    var p = config(root, "reader-one", "fixture-read-secret");
    assertFalse(p.toString().contains("secret"));
    assertFalse(p.toString().contains("reader-one"));
    for (String endpoint :
        List.of(
            "http://fixture.invalid",
            "https://secret@host",
            "https://host/?secret",
            "https://host/#secret",
            "https://host/secret",
            "bad secret")) {
      var error =
          assertThrows(IllegalArgumentException.class, () -> R2Storage.checkedEndpoint(endpoint));
      assertFalse(error.getMessage().contains("secret"));
    }
    for (String missing : Arrays.asList(null, "", " ")) {
      assertThrows(
          IllegalArgumentException.class,
          () -> R2Storage.recoveryReader("a", "", "fixture", "auto", missing, "fixture-secret"));
      assertThrows(
          IllegalArgumentException.class,
          () -> R2Storage.recoveryReader("a", "", "fixture", "auto", "reader-one", missing));
      assertThrows(
          IllegalStateException.class,
          () -> storage(config(root, missing, "fixture-secret")).openClient(true));
      assertThrows(
          IllegalStateException.class,
          () -> storage(config(root, "reader-one", missing)).openClient(true));
    }
    assertThrows(
        IllegalStateException.class,
        () ->
            R2Storage.recoveryReader("a", "", "fixture", "auto", "reader-one", "fixture-secret")
                .openClient(false));
    assertEquals(0, bucket.requests);
  }

  @Test
  void sdkBlocksMutationsBeforeTransmissionIncludingAdminFallbackAndSharedKey() {
    for (String reader : List.of("reader-one", "", "writer")) {
      var store = storage(config(root, reader, reader.isEmpty() ? "" : "fixture-secret"));
      assertEquals(
          !reader.equals("reader-one"), store.warnings().contains("R2_RESTORE_KEY_NOT_SEPARATE"));
      try (var client = store.openClient(true)) {
        assertTrue(store.list(client, "full/").isEmpty());
        int requests = bucket.requests;
        assertThrows(
            RuntimeException.class, () -> client.headObject(r -> r.bucket("other").key("probe")));
        assertThrows(
            RuntimeException.class,
            () -> client.putObject(r -> r.bucket("fixture").key("probe"), RequestBody.empty()));
        assertThrows(
            RuntimeException.class,
            () -> client.deleteObject(r -> r.bucket("fixture").key("probe")));
        assertThrows(
            RuntimeException.class,
            () -> client.createMultipartUpload(r -> r.bucket("fixture").key("probe")));
        assertEquals(requests, bucket.requests);
      }
    }
  }

  @Test
  void readerRotationAndFixturePolicyAreIndependentOfClientGuard() throws Exception {
    var original = storage(config(root, "reader-one", "old-secret"));
    Path sample = Files.writeString(root.resolve("sample"), "my sample");
    try (var writer = original.openClient(false);
        var old = original.openClient(true);
        var raw =
            S3Client.builder()
                .httpClient(bucket)
                .region(Region.of("auto"))
                .endpointOverride(java.net.URI.create("https://fixture.invalid"))
                .forcePathStyle(true)
                .credentialsProvider(
                    StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("reader-one", "old-secret")))
                .build()) {
      original.upload(writer, "probe", sample, "text/plain", Map.of());
      assertEquals(1, original.list(old, "").size());
      assertEquals(9L, original.head(old, "probe").contentLength());
      original.download(old, "probe", root.resolve("copy"));
      assertEquals("my sample", Files.readString(root.resolve("copy")));
      assertEquals(9L, original.head(raw, "probe").contentLength());
      assertEquals(
          403,
          assertThrows(
                  S3Exception.class,
                  () -> original.upload(raw, "new-probe", sample, "text/plain", Map.of()))
              .statusCode());
      assertEquals(
          403,
          assertThrows(
                  S3Exception.class, () -> raw.deleteObject(r -> r.bucket("fixture").key("probe")))
              .statusCode());
      bucket.reader = "reader-two";
      assertEquals(403, assertThrows(S3Exception.class, () -> original.list(old, "")).statusCode());
      var rotated = storage(config(root, "reader-two", "new-secret"));
      try (var client = rotated.openClient(true)) {
        assertEquals(1, rotated.list(client, "").size());
        assertEquals(9L, rotated.head(client, "probe").contentLength());
      }
    }
  }

  @Test
  void twoArchiveRoundsFullBackupAndDrillSurviveLostWorkerState() throws Exception {
    var config = config(root.resolve("worker"), "reader-one", "read-secret");
    var storage = storage(config);
    var state = new BackupStateStore(mapper, config, clock);
    state.initialize();
    var operations = new BackupStateOperations(state);
    var archive =
        new BinlogArchiveService(state, mysql, storage, mapper, operations, logs, clock, root);
    Files.writeString(root.resolve("auto.cnf"), "server-uuid=" + UUID);
    for (String name : List.of(FOUR, FIVE, SIX)) {
      try (var input = getClass().getResourceAsStream("/recovery/" + name + ".b64")) {
        Files.write(root.resolve(name), Base64.getMimeDecoder().decode(input.readAllBytes()));
      }
    }
    when(mysql.query("SELECT @@server_uuid")).thenReturn(UUID);
    String first = FOUR + "\t" + Files.size(root.resolve(FOUR)) + "\tNo\n";
    when(mysql.query("SHOW MASTER STATUS")).thenReturn(FIVE + "\t656");
    when(mysql.query("SHOW BINARY LOGS")).thenReturn(first + FIVE + "\t656\tNo");
    archive.performBinlogArchive(false);
    when(mysql.query("SHOW MASTER STATUS")).thenReturn(SIX + "\t157");
    when(mysql.query("SHOW BINARY LOGS"))
        .thenReturn(
            first + FIVE + "\t" + Files.size(root.resolve(FIVE)) + "\tNo\n" + SIX + "\t157\tNo");
    archive.performBinlogArchive(false);
    assertEquals(3, bucket.manifestWrites);
    when(mysql.compareQuery(anyBoolean(), anyString(), anyLong()))
        .thenAnswer(c -> BackupDrillTests.cursor(c.getArgument(1), "", SIX + "\t157"));
    doAnswer(c -> Files.writeString(c.getArgument(0, Path.class), BackupDrillTests.dump(SIX, 157)))
        .when(mysql)
        .dump(any());
    var full = new FullBackupService(state, mysql, storage, mapper, operations, logs, clock, root);
    String id = full.performFullBackup().get("backupId").toString();
    assertTrue(bucket.objects.containsKey("full/" + id + ".sql.gz"));
    assertTrue(bucket.objects.containsKey("binlogs/" + FOUR));
    assertTrue(bucket.objects.containsKey("binlogs/" + FIVE));
    assertTrue(bucket.objects.containsKey("metadata/" + id + ".json"));
    assertTrue(bucket.objects.containsKey("metadata/binlog-manifest.json"));
    try (var writer = storage.openClient(false)) {
      assertEquals(
          412,
          assertThrows(
                  S3Exception.class,
                  () -> storage.writeManifest(writer, new byte[0], Map.of(), "stale"))
              .statusCode());
    }
    // A duplicate timestamp cannot replace an existing dump. Failure also cleans the workspace.
    assertThrows(S3Exception.class, full::performFullBackup);
    try (var files = Files.list(state.workDir())) {
      assertEquals(0, files.count());
    }
    checkFreshWorker(id);
  }

  @Test
  void lockedProbesCanBeReadButNotReplacedOrDeleted() throws Exception {
    var storage = storage(config(root, "reader-one", "fixture-secret"));
    try (var writer = storage.openClient(false);
        var reader = storage.openClient(true)) {
      for (String prefix : R2TestBucket.LOCKED) {
        String probe = prefix + "test-probe";
        storage.uploadBytes(writer, probe, new byte[] {1}, "text/plain", Map.of());
        assertEquals(
            403,
            assertThrows(
                    S3Exception.class,
                    () ->
                        writer.putObject(r -> r.bucket("fixture").key(probe), RequestBody.empty()))
                .statusCode());
        assertEquals(
            403,
            assertThrows(
                    S3Exception.class,
                    () -> writer.deleteObject(r -> r.bucket("fixture").key(probe)))
                .statusCode());
        assertEquals(1, storage.head(reader, probe).contentLength());
        storage.download(reader, probe, root.resolve("copy"));
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(root.resolve("copy")));
      }
    }
  }

  private void checkFreshWorker(String id) throws Exception {
    var fresh = config(root.resolve("fresh"), "reader-one", "read-secret");
    var empty = new BackupStateStore(mapper, fresh, clock);
    empty.initialize();
    ExecutorService executor = mock(ExecutorService.class);
    doAnswer(
            c -> {
              c.getArgument(0, Runnable.class).run();
              return null;
            })
        .when(executor)
        .execute(any());
    when(mysql.reserveRecovery()).thenReturn(mock(RecoverySession.class));
    var service =
        new BackupService(
            fresh,
            empty,
            mysql,
            storage(fresh),
            mapper,
            executor,
            logs,
            null,
            clock,
            new BackupMetrics(
                empty, clock, new io.micrometer.core.instrument.simple.SimpleMeterRegistry()));
    assertEquals(
        List.of(id),
        service.listBackups().stream().map(BackupService.BackupMetadata::backupId).toList());
    assertEquals(2, service.listBinlogs().size());
    assertEquals(false, service.status().get("stateAvailable"));
    assertEquals(List.of(), service.status().get("r2Warnings"));
    assertEquals("NONE", service.latestDrill().get("status"));
    assertFalse(Files.exists(fresh.stateDir().resolve("audit.jsonl")));
    service.startDrill("admin", id);
    assertEquals("PASS", service.latestDrill().get("status"));
    assertEquals(13, service.latestDrill().get("verifiedTables"));
    String key = "metadata/" + id + ".json";
    var valid = bucket.objects.get(key);
    var modified = mapper.readTree(valid.bytes());
    ((com.fasterxml.jackson.databind.node.ArrayNode) modified.get("databases"))
        .add("private@example.test");
    bucket.objects.put(
        key, new R2TestBucket.Item(mapper.writeValueAsBytes(modified), "bad", Map.of()));
    var error = assertThrows(IllegalStateException.class, service::listBackups);
    assertFalse(error.getMessage().contains("private@example.test"));
    try (var files = Files.list(empty.workDir())) {
      assertEquals(0, files.count());
    }
  }
}
