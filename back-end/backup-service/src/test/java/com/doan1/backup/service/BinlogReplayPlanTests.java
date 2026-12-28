package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Real MySQL 8.0.46 synthetic ROW logs, server 31. Dump at 4:375 after scratch schema. File 4:
 * ALTER reviews, INSERT. File 5: a two-schema transaction ending at 656, a deletion in the same
 * second ending at 994, then a later insert. File 6: unrelated schema.
 */
class BinlogReplayPlanTests {
  private static final String FIRST = "doan1-bin.000004";
  private static final String NEXT = "doan1-bin.000005";
  private static final String LAST = "doan1-bin.000006";
  private static final String BEFORE_DELETE = NEXT + ":656";
  private final S3Client client = mock(S3Client.class);
  private final R2Storage storage = mock(R2Storage.class);
  private final Map<String, byte[]> objects = new HashMap<>();
  private final Map<String, HeadObjectResponse> heads = new HashMap<>();
  @TempDir Path work;

  @BeforeEach
  void bucket() throws Exception {
    for (var file : java.util.List.of(FIRST, NEXT, LAST)) {
      try (var input = getClass().getResourceAsStream("/recovery/" + file + ".b64")) {
        byte[] bytes = Base64.getMimeDecoder().decode(input.readAllBytes());
        objects.put(file, bytes);
        heads.put(
            file,
            HeadObjectResponse.builder()
                .contentLength((long) bytes.length)
                .lastModified(Instant.parse("2030-01-01T00:00:00Z"))
                .metadata(
                    Map.of(
                        "sha256", BackupService.sha256(Files.write(work.resolve("hash"), bytes))))
                .build());
      }
    }
    when(storage.head(eq(client), startsWith("binlogs/")))
        .thenAnswer(
            invocation -> {
              String file = invocation.<String>getArgument(1).substring(8);
              if (!heads.containsKey(file)) throw S3Exception.builder().statusCode(404).build();
              return heads.get(file);
            });
    doAnswer(
            invocation -> {
              String file = invocation.<String>getArgument(1).substring(8);
              Files.write((Path) invocation.getArgument(2), objects.get(file));
              return null;
            })
        .when(storage)
        .download(eq(client), startsWith("binlogs/"), any(Path.class));
  }

  private BinlogReplayPlan plan(String target) throws Exception {
    var plan =
        BinlogReplayPlan.prepare(storage, client, work, backup("20261226", 375), target, null);
    plan.requireCurrent(storage, client);
    return plan;
  }

  private BackupService.BackupMetadata backup(String day, long pos) {
    return new BackupService.BackupMetadata(
        1,
        "doan1-full-" + day + "T194557Z",
        "2026-12-" + day.substring(6) + "T19:45:57.600Z",
        "0".repeat(64),
        123,
        BackupService.DATABASES,
        FIRST,
        pos);
  }

  @Test
  void rejectsReusedLegacyLogNumbersFromBeforeTheBackup() {
    var later = backup("20261227", 375);
    var position =
        assertThrows(
            IllegalStateException.class,
            () -> BinlogReplayPlan.prepare(storage, client, work, later, BEFORE_DELETE, null));
    assertTrue(position.getMessage().contains("SOURCE_HISTORY"));
    var time =
        assertThrows(
            IllegalStateException.class,
            () ->
                BinlogReplayPlan.prepare(
                    storage, client, work, later, "2026-12-26T19:45:59Z", null));
    assertTrue(time.getMessage().contains("BEFORE"));
  }

  private void rejects(String target, String reason) {
    var ex = assertThrows(IllegalStateException.class, () -> plan(target));
    assertTrue(ex.getMessage().contains(reason), ex.getMessage());
  }

  @Test
  void rejectsMissingStartGapOrTamperedFile() {
    var start = heads.remove(FIRST);
    rejects(BEFORE_DELETE, "MISSING_START");
    heads.put(FIRST, start);
    var middle = heads.remove(NEXT);
    rejects(LAST + ":400", "GAP");
    heads.put(NEXT, middle);
    objects.get(NEXT)[120] ^= 1;
    rejects(BEFORE_DELETE, "SHA256");
  }

  @Test
  void rejectsTargetPastVerifiedCoverage() {
    heads.remove(LAST);
    rejects("2026-12-27T03:00:00Z", "UNPROVEN");
    rejects("2026-12-25T03:30:00Z", "BEFORE");
    rejects(NEXT + ":659", "BOUNDARY");
  }

  @Test
  void stopsAtTransactionBoundaryWithinSameSecond() throws Exception {
    var p = plan(BEFORE_DELETE);
    assertEquals(NEXT, p.stopFile());
    assertEquals(656, p.stopPosition());
    assertEquals(3, p.transactions());
    assertEquals("2026-12-26T19:46:01.109858Z", p.lastCommitUtc());
    rejects("2026-12-26T19:46:01Z", "AMBIGUOUS");
    rejects(NEXT + ":625", "BOUNDARY");
    rejects(NEXT + ":506", "BOUNDARY");
    assertEquals(602, plan(FIRST + ":602").stopPosition());
    assertEquals(656, plan("2026-12-26T19:46:01.110Z").stopPosition());
  }

  @Test
  void ignoresGapStrictlyAfterProvenStop() throws Exception {
    heads.remove(NEXT);
    assertEquals(916, plan(FIRST + ":916").stopPosition());
    verify(storage, never()).head(client, "binlogs/" + NEXT);
    rejects("2026-12-26T19:45:59Z", "UNPROVEN");
  }

  @Test
  void acceptsEquivalentOffsetsAndRequiresEvidenceForTime() throws Exception {
    var a = plan("2026-12-26T19:45:59Z");
    var b = plan("2026-12-27T02:45:59+07:00");
    assertEquals(a, b);
    assertEquals(FIRST, a.stopFile());
    assertEquals(916, a.stopPosition());
    assertEquals(2, a.archives().size());
    assertThrows(IllegalArgumentException.class, () -> plan("2026-12-26T19:45:59"));
  }

  @Test
  void rejectsForeignSchemaBadSizeAndWrongSource() {
    rejects(LAST + ":400", "SCOPE");
    var original = heads.get(NEXT);
    heads.put(NEXT, original.toBuilder().contentLength(1L).build());
    rejects(BEFORE_DELETE, "SIZE");
    heads.put(
        NEXT,
        original.toBuilder()
            .metadata(
                Map.of(
                    "sha256",
                    original.metadata().get("sha256"),
                    "source-uuid",
                    "448f69ea-6093-4edb-8435-bcbea1831210"))
            .build());
    rejects(BEFORE_DELETE, "SOURCE");
  }

  @Test
  void rechecksVersionsAndStartBoundary() {
    assertThrows(
        IllegalStateException.class,
        () ->
            BinlogReplayPlan.prepare(
                storage, client, work, backup("20261226", 374), BEFORE_DELETE, null));
    var original = heads.get(FIRST);
    when(storage.head(client, "binlogs/" + FIRST))
        .thenReturn(original, original.toBuilder().eTag("replaced").build());
    rejects(BEFORE_DELETE, "OBJECT_CHANGED");
  }

  @Test
  void rejectsCorruptEventEvenIfObjectChecksumIsRefreshed() throws Exception {
    objects.get(NEXT)[400] ^= 1;
    rehash(NEXT);
    rejects(BEFORE_DELETE, "INVALID_OR_UNSUPPORTED_BINLOG");
  }

  @Test
  void rejectsRotatedFileFromAnotherServerEvenWhenChecksumMatches() throws Exception {
    objects.get(NEXT)[9] = 32;
    replaceCrc(NEXT, 4, 126);
    rejects(BEFORE_DELETE, "SOURCE_HISTORY");
  }

  @Test
  void rejectsUnexpectedDefaultDatabaseAndForeignTableInMultiSchemaTransaction() throws Exception {
    byte[] bytes = objects.get(NEXT);
    int db = 328 - 4 - 1 - "BEGIN".length() - "doan1_review".length();
    byte original = bytes[db];
    bytes[db] = 'X';
    replaceCrc(NEXT, 236, 328);
    rejects(BEFORE_DELETE, "SCOPE");
    bytes[db] = original;
    replaceCrc(NEXT, 236, 328);
    bytes[506 + 19 + 9] = 'X';
    replaceCrc(NEXT, 506, 582);
    rejects(BEFORE_DELETE, "SCOPE");
  }

  private void replaceCrc(String file, int from, int end) throws Exception {
    byte[] bytes = objects.get(file);
    var crc = new java.util.zip.CRC32();
    crc.update(bytes, from, end - 4 - from);
    java.nio.ByteBuffer.wrap(bytes)
        .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        .putInt(end - 4, (int) crc.getValue());
    rehash(file);
  }

  private void rehash(String file) throws Exception {
    String hash = BackupService.sha256(Files.write(work.resolve("hash"), objects.get(file)));
    heads.put(file, heads.get(file).toBuilder().metadata(Map.of("sha256", hash)).build());
  }

  @Test
  void usesOnlyLocalVerifiedFilesInOneUtcReplay() throws Exception {
    var replay = plan(BEFORE_DELETE);
    var command = MysqlClient.binlogCommand(work, 375, replay);
    assertEquals("UTC", command.environment().get("TZ"));
    assertFalse(command.environment().containsKey("MYSQL_PWD"));
    assertEquals(
        java.util.List.of(
            "mysqlbinlog",
            "--no-defaults",
            "--verify-binlog-checksum",
            "--skip-gtids",
            "--start-position=375",
            "--stop-position=656",
            work.resolve(FIRST).toString(),
            work.resolve(NEXT).toString()),
        command.command());
    var earlier = plan("2026-12-26T19:45:59Z");
    assertEquals(java.util.List.of(work.resolve(FIRST)), earlier.replayFiles(work));
  }
}
