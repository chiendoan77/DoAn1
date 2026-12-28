package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Object;

class BinlogArchiveServiceTests {
  static final String UUID = "10000000-1234-4321-9876-100000000000";
  static final String FOUR = "doan1-bin.000004",
      FIVE = "doan1-bin.000005",
      SIX = "doan1-bin.000006";
  static final String FLUSH = "FLUSH BINARY LOGS";
  static final Instant NOW = Instant.parse("2026-12-26T19:47:01Z");
  final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  final ObjectMapper mapper = new ObjectMapper();
  final MysqlClient mysql = mock(MysqlClient.class);
  final R2Storage storage = mock(R2Storage.class);
  final S3Client client = mock(S3Client.class);
  final Map<String, HeadObjectResponse> heads = new HashMap<>();
  final Map<String, byte[]> data = new HashMap<>();
  @TempDir Path dir;
  BackupStateStore state;
  BackupProperties properties;
  BinlogArchiveService archive;

  private void put(String key, Map<String, String> metadata, byte[] bytes) {
    data.put(key, bytes);
    heads.put(
        key,
        HeadObjectResponse.builder()
            .eTag(java.util.UUID.randomUUID().toString())
            .metadata(metadata)
            .contentLength((long) bytes.length)
            .lastModified(NOW)
            .build());
  }

  @BeforeEach
  void setup() throws Exception {
    properties =
        new BackupProperties(dir, null, null, null, new BackupProperties.Schedule(86400, 60));
    state = new BackupStateStore(mapper, properties, clock);
    state.initialize();
    archive =
        new BinlogArchiveService(
            state,
            mysql,
            storage,
            mapper,
            new BackupStateOperations(state),
            new BackupLogBuffer(clock),
            clock,
            dir);
    Files.writeString(
        dir.resolve("auto.cnf"), "[auto]" + System.lineSeparator() + "server-uuid=" + UUID);
    for (String name : List.of(FOUR, FIVE, SIX)) {
      try (var in = getClass().getResourceAsStream("/recovery/" + name + ".b64")) {
        Files.write(dir.resolve(name), Base64.getMimeDecoder().decode(in.readAllBytes()));
      }
    }
    when(mysql.query("SELECT @@server_uuid")).thenReturn(UUID);
    index(FIVE, 656, FOUR);
    when(storage.openClient(false)).thenReturn(client);
    when(storage.list(eq(client), anyString()))
        .thenAnswer(
            call ->
                heads.keySet().stream()
                    .filter(key -> key.startsWith(call.getArgument(1, String.class)))
                    .map(key -> S3Object.builder().key(key).build())
                    .toList());
    when(storage.exists(eq(client), anyString()))
        .thenAnswer(call -> heads.containsKey(call.getArgument(1, String.class)));
    when(storage.head(eq(client), anyString()))
        .thenAnswer(call -> heads.get(call.getArgument(1, String.class)));
    doAnswer(
            call -> {
              var old = heads.get(ArchiveGuard.MANIFEST);
              assertEquals(old == null ? null : old.eTag(), call.getArgument(3, String.class));
              put(ArchiveGuard.MANIFEST, call.getArgument(2), call.getArgument(1));
              return null;
            })
        .when(storage)
        .writeManifest(eq(client), any(), anyMap(), nullable(String.class));
    doAnswer(
            call -> {
              String key = call.getArgument(1);
              assertFalse(heads.containsKey(key));
              put(key, call.getArgument(4), Files.readAllBytes(call.getArgument(2)));
              return null;
            })
        .when(storage)
        .upload(eq(client), anyString(), any(), anyString(), anyMap());
    doAnswer(
            call -> {
              Files.write(
                  call.getArgument(2, Path.class), data.get(call.getArgument(1, String.class)));
              return null;
            })
        .when(storage)
        .download(eq(client), anyString(), any());
  }

  void index(String active, long position, String... closed) throws IOException {
    StringBuilder lines = new StringBuilder();
    for (String file : closed) lines.append(file + "\t" + Files.size(dir.resolve(file)) + "\tNo\n");
    when(mysql.query("SHOW MASTER STATUS")).thenReturn(active + "\t" + position);
    when(mysql.query("SHOW BINARY LOGS")).thenReturn(lines + active + "\t" + position + "\tNo");
  }

  Map<String, Object> status(long seconds) throws IOException {
    var result = state.readStatus();
    BinlogWindow.describe(result, NOW.plusSeconds(seconds), 60);
    return result;
  }

  @Test
  void measuresOnlyCommittedPrefixAndDetectsStaleWorker() throws Exception {
    byte[] bytes = Files.readAllBytes(dir.resolve(FIVE));
    bytes[21] |= 1;
    Files.write(dir.resolve(FIVE), bytes);
    archive.performBinlogArchive(false);
    var s = status(0);
    assertEquals("PENDING", s.get("binlogHealth"));
    assertEquals(59L, s.get("unarchivedAgeSeconds"));
    assertEquals("2026-12-26T19:46:01.109858Z", s.get("oldestUnarchivedCommitAt"));
    assertEquals("2026-12-26T19:45:59.903878Z", s.get("lastVerifiedCommitAt"));
    assertNotNull(s.get("lastBinlogRotationAt"));
    assertNotNull(s.get("lastBinlogUploadAt"));
    assertFalse(heads.containsKey("binlogs/" + FIVE));
    assertEquals("STALE", status(121).get("binlogHealth"));
    assertNull(status(121).get("unarchivedAgeSeconds"));
    verify(mysql, never()).executePrimarySql(anyString());
  }

  @Test
  void lowTrafficIsNotAStalledWorkerAndDoesNotTriggerRotation() throws Exception {
    index(FOUR, 157);
    archive.performBinlogArchive(false);
    assertEquals("IDLE", status(60).get("binlogHealth"));
    assertNull(status(60).get("lastBinlogUploadAt"));
    assertNull(status(60).get("lastVerifiedCommitAt"));
    assertEquals("STALE", status(121).get("binlogHealth"));
    verify(mysql, never()).executePrimarySql(anyString());
  }

  @Test
  void rotatesOnlyAfterReadbackAndRescans() throws Exception {
    doAnswer(
            call -> {
              verify(storage).download(eq(client), eq("binlogs/" + FOUR), any());
              index(SIX, 157, FOUR, FIVE);
              return null;
            })
        .when(mysql)
        .executePrimarySql(FLUSH);
    archive.performBinlogArchive(true);
    assertEquals("IDLE", status(0).get("binlogHealth"));
    assertEquals("2026-12-26T19:46:02.313605Z", status(0).get("lastVerifiedCommitAt"));
    assertEquals(UUID, heads.get("binlogs/" + FIVE).metadata().get("source-uuid"));
    verify(mysql, times(1)).executePrimarySql(FLUSH);
  }

  @Test
  void gapBeforeActiveSurvivesSuccessfulScanAndOutage() throws Exception {
    index(SIX, 157, FOUR);
    archive.performBinlogArchive(false);
    assertNull(status(0).get("lastBinlogArchiveError"));
    assertEquals(List.of("5..5"), status(0).get("missingBinlogs"));
    assertEquals("GAP", status(0).get("binlogHealth"));
    assertNull(status(0).get("lastVerifiedCommitAt"));
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    when(storage.openClient(false)).thenThrow(new IllegalStateException("offline"));
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(false));
    assertEquals(List.of("5..5"), status(0).get("missingBinlogs"));
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void detectsLostFirstFileAfterLocalPurge() throws Exception {
    archive.performBinlogArchive(false);
    heads.remove("binlogs/" + FOUR);
    index(FIVE, 656);
    archive.performBinlogArchive(false);
    assertEquals(List.of("4..4"), status(0).get("missingBinlogs"));
  }

  @Test
  void readbackFailureBlocksRotationThenResumesWithoutOverwrite() throws Exception {
    doThrow(new IOException("offline"))
        .doAnswer(
            call -> {
              Files.write(call.getArgument(2, Path.class), data.get("binlogs/" + FOUR));
              return null;
            })
        .when(storage)
        .download(eq(client), anyString(), any());
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertEquals("ERROR", status(0).get("binlogHealth"));
    assertNull(status(0).get("lastBinlogUploadAt"));
    verify(mysql, never()).executePrimarySql(FLUSH);
    archive.performBinlogArchive(false);
    assertEquals("PENDING", status(0).get("binlogHealth"));
    verify(storage, times(1))
        .upload(eq(client), eq("binlogs/" + FOUR), any(), anyString(), anyMap());
  }

  @Test
  void newPrimaryMustNotReuseOldKeysEvenForIdenticalData() throws Exception {
    archive.performBinlogArchive(false);
    var old = Map.copyOf(heads);
    String other = UUID.replaceFirst("1", "2");
    Files.writeString(dir.resolve("auto.cnf"), "server-uuid=" + other);
    when(mysql.query("SELECT @@server_uuid")).thenReturn(other);
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertEquals(old, heads);
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void wrongHashAndReusedActiveNumberBlockEveryWrite() throws Exception {
    archive.performBinlogArchive(false);
    var old = Map.copyOf(heads);
    byte[] collision = Files.readAllBytes(dir.resolve(FOUR));
    collision[152] ^= 1;
    Files.write(dir.resolve(FOUR), collision);
    assertTrue(
        assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true))
            .getMessage()
            .contains("BINLOG_NAME_CONFLICT"));
    index(FOUR, 157);
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertEquals(old, heads);
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void unboundLegacyBucketRemainsReadOnly() throws Exception {
    put("full/legacy.sql.gz", Map.of(), new byte[16]);
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertEquals(Set.of("full/legacy.sql.gz"), heads.keySet());
    put(ArchiveGuard.MANIFEST, Map.of(), new byte[16]);
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    verify(storage, never()).writeManifest(any(), any(), anyMap(), nullable(String.class));
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void missingMasterStatusOrMismatchedMountStopsBeforeWrites() throws Exception {
    when(mysql.query("SHOW MASTER STATUS")).thenReturn("");
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    index(FIVE, 656, FOUR);
    Files.writeString(dir.resolve("auto.cnf"), "server-uuid=other");
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertTrue(heads.isEmpty());
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void invalidActiveCrcCannotReportIdleOrLag() throws Exception {
    var bytes = Files.readAllBytes(dir.resolve(FIVE));
    bytes[200] ^= 2;
    Files.write(dir.resolve(FIVE), bytes);
    archive.performBinlogArchive(false);
    assertEquals("UNKNOWN", status(0).get("binlogHealth"));
    assertNull(status(0).get("unarchivedAgeSeconds"));
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void unreadableRemoteCopyMustNotCauseAnOverwriteOrRotation() throws Exception {
    archive.performBinlogArchive(false);
    var original = Map.copyOf(heads);
    data.get("binlogs/" + FOUR)[90] ^= 1;
    var restarted =
        new BinlogArchiveService(
            state,
            mysql,
            storage,
            mapper,
            new BackupStateOperations(state),
            new BackupLogBuffer(clock),
            clock,
            dir);
    assertTrue(
        assertThrows(IllegalStateException.class, () -> restarted.performBinlogArchive(true))
            .getMessage()
            .contains("BINLOG_SHA256_MISMATCH"));
    assertEquals(original, heads);
    verify(mysql, never()).executePrimarySql(FLUSH);
  }

  @Test
  void disconnectedAfterRotationRetriesOnlyTheClosedFile() throws Exception {
    doAnswer(
            call -> {
              index(SIX, 157, FOUR, FIVE);
              when(storage.openClient(false))
                  .thenThrow(new IllegalStateException("offline"))
                  .thenReturn(client);
              return null;
            })
        .when(mysql)
        .executePrimarySql(FLUSH);
    assertThrows(IllegalStateException.class, () -> archive.performBinlogArchive(true));
    assertEquals("ERROR", status(0).get("binlogHealth"));
    assertNull(status(0).get("unarchivedAgeSeconds"));
    assertTrue(Files.exists(dir.resolve(FIVE)));
    assertFalse(heads.containsKey("binlogs/" + FIVE));
    archive.performBinlogArchive(false);
    assertEquals("IDLE", status(0).get("binlogHealth"));
    assertTrue(heads.containsKey("binlogs/" + FIVE));
    verify(mysql, times(1)).executePrimarySql(FLUSH);
  }

  @Test
  void preparationReservesWorkerAndAuditsActor() throws Exception {
    var executor = mock(ExecutorService.class);
    var service =
        new BackupService(
            properties,
            state,
            mysql,
            storage,
            mapper,
            executor,
            new BackupLogBuffer(clock),
            null,
            clock,
            new BackupMetrics(
                state, clock, new io.micrometer.core.instrument.simple.SimpleMeterRegistry()));
    var job = service.startPrepareBinlogs("operator");
    assertEquals("RUNNING", job.get("status"));
    assertEquals(job.get("jobId"), service.status().get("operationId"));
    assertEquals(
        409,
        assertThrows(ResponseStatusException.class, () -> service.startPrepareBinlogs("other"))
            .getStatusCode()
            .value());
    String audit = Files.readString(dir.resolve("audit.jsonl"));
    assertTrue(audit.contains("operator") && audit.contains("prepare_binlogs"));
  }
}
