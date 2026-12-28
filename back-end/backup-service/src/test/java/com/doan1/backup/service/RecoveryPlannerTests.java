package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Object;

class RecoveryPlannerTests {
  private static final String ID = "doan1-full-20261208T100000Z";
  private static final String PROJECT = "doan1-dr-test";
  private static final String UUID = "9a575950-e977-47eb-a169-fb2aeb92ab4a";
  private static final String META = "metadata/" + ID + ".json";
  private static final String FULL = "full/" + ID + ".sql.gz";
  private static final Map<String, String> TABLES =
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
  @TempDir Path temp;
  private final R2Storage storage = mock(R2Storage.class);
  private final S3Client client = mock(S3Client.class);
  private RecoveryPlanner planner;
  private byte[] archive;
  private byte[] metadata;

  private byte[] dump(String missing) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
      for (var t : TABLES.entrySet()) {
        if (t.getKey().equals(missing)) continue;
        gzip.write(
            ("USE `"
                    + t.getKey()
                    + "`;\nCREATE TABLE `"
                    + t.getValue()
                    + "` (\n id int);\n"
                    + "CREATE TABLE `flyway_schema_history` (\n success tinyint);\n")
                .getBytes(StandardCharsets.UTF_8));
      }
      gzip.write("-- Dump completed on 2026-12-08 10:00:00\n".getBytes(StandardCharsets.UTF_8));
    }
    return bytes.toByteArray();
  }

  private void setArchive(byte[] content) throws Exception {
    archive = content;
    String hash = BackupService.sha256(Files.write(temp.resolve("fixture.gz"), content));
    metadata =
        new ObjectMapper()
            .writeValueAsBytes(
                new BackupService.BackupMetadata(
                    1,
                    ID,
                    "2026-12-08T10:00:01Z",
                    hash,
                    content.length,
                    List.copyOf(TABLES.keySet()),
                    null,
                    0));
  }

  @BeforeEach
  void fixture() throws Exception {
    setArchive(dump(""));
    when(storage.openClient(true)).thenReturn(client);
    when(storage.bucket()).thenReturn("read-test");
    when(storage.head(eq(client), startsWith("metadata/")))
        .thenAnswer(
            i ->
                HeadObjectResponse.builder()
                    .contentLength(META.equals(i.getArgument(1)) ? (long) metadata.length : 1L)
                    .build());
    when(storage.head(client, FULL))
        .thenAnswer(i -> HeadObjectResponse.builder().contentLength((long) archive.length).build());
    doAnswer(
            i -> {
              String key = i.getArgument(1);
              byte[] bytes =
                  switch (key) {
                    case META -> metadata;
                    case FULL -> archive;
                    case "metadata/doan1-full-20261208T110000Z.json" ->
                        "{".getBytes(StandardCharsets.UTF_8);
                    default -> throw new AssertionError("Unexpected object " + key);
                  };
              Files.write((Path) i.getArgument(2), bytes);
              return null;
            })
        .when(storage)
        .download(eq(client), anyString(), any(Path.class));
    planner = new RecoveryPlanner(storage, temp);
  }

  @Test
  void rejectsObjectChangesDuringDownload() {
    var original =
        HeadObjectResponse.builder().contentLength((long) metadata.length).eTag("first").build();
    when(storage.head(client, META))
        .thenReturn(original, original.toBuilder().eTag("other").build());
    assertEquals(
        "OBJECT_CHANGED",
        assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID))
            .getMessage());
    when(storage.head(client, META)).thenReturn(original);
    var full =
        HeadObjectResponse.builder().contentLength((long) archive.length).eTag("original").build();
    when(storage.head(client, FULL)).thenReturn(full, full.toBuilder().eTag("other").build());
    assertEquals(
        "OBJECT_CHANGED",
        assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID))
            .getMessage());
  }

  @Test
  void malformedEncodingDoesNotHideHealthyBackup() throws Exception {
    String bad = "metadata/doan1-full-20261208T120000Z.json";
    when(storage.list(client, "metadata/"))
        .thenReturn(
            List.of(S3Object.builder().key(bad).build(), S3Object.builder().key(META).build()));
    when(storage.head(client, bad))
        .thenReturn(HeadObjectResponse.builder().contentLength(4L).build());
    doAnswer(
            invocation -> {
              Files.write(
                  (Path) invocation.getArgument(2), new byte[] {0, 0, (byte) 255, (byte) 254});
              return null;
            })
        .when(storage)
        .download(eq(client), eq(bad), any(Path.class));
    var entries = planner.list();
    assertEquals("INVALID", entries.getFirst().status());
    assertEquals("AVAILABLE", entries.getLast().status());
  }

  @Test
  void rejectsMissingOrDifferentDumpCoordinatesBeforeReadingBinlogs() throws Exception {
    assertEquals(
        "MISSING_START_COORDINATES",
        assertThrows(
                IllegalStateException.class,
                () -> planner.prepare(ID, PROJECT, UUID, "doan1-bin.000005:656"))
            .getMessage());
    var mapper = new ObjectMapper();
    var node = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(metadata);
    node.put("binlogStartFile", "doan1-bin.000004").put("binlogStartPosition", 375);
    metadata = mapper.writeValueAsBytes(node);
    assertEquals(
        "DUMP_COORDINATE_MISMATCH",
        assertThrows(
                IllegalStateException.class,
                () -> planner.prepare(ID, PROJECT, UUID, "doan1-bin.000005:656"))
            .getMessage());
    verify(storage, never()).head(eq(client), startsWith("binlogs/"));
    try (var files = Files.list(temp)) {
      assertEquals(1, files.count());
    }
  }

  @Test
  void fullOnlyRestoresWithNoPrimaryNoManifestAndNoBinlogs() throws Exception {
    String plan;
    try (var first = planner.prepare(ID, PROJECT, UUID)) {
      plan = first.plan().planId();
      assertEquals(12, first.plan().tables().size());
      assertEquals("FULL_ONLY", first.plan().mode());
      assertNull(first.plan().binlogStartFile());
    }
    try (var next = planner.prepare(ID, PROJECT, UUID)) {
      var result =
          RecoveryExecutor.restore(
              next,
              plan,
              UUID,
              (file, approved) -> {
                assertTrue(Files.readString(file).contains("USE `doan1_identity`"));
                return Map.of("accounts", 2L);
              });
      assertEquals(2L, result.get("accounts"));
    }
    verify(storage, never()).openClient(false);
    verify(storage, never()).list(any(), anyString());
    try (var paths = Files.list(temp)) {
      assertEquals(1, paths.count());
    }
  }

  @Test
  void keepsValidBackupWhenAnotherMetadataFileIsCorrupt() throws Exception {
    when(storage.list(client, "metadata/"))
        .thenReturn(
            List.of(
                S3Object.builder().key("metadata/doan1-full-20261208T110000Z.json").build(),
                S3Object.builder().key("metadata/binlog-manifest.json").build(),
                S3Object.builder().key(META).build()));
    var result = planner.list();
    assertEquals(2, result.size());
    assertTrue(result.stream().anyMatch(item -> item.status().equals("INVALID")));
    assertTrue(
        result.stream()
            .anyMatch(item -> item.status().equals("AVAILABLE") && item.backupId().equals(ID)));
    verify(storage, never()).download(any(), eq(FULL), any());
  }

  @Test
  void rejectsCorruptDumpBeforeImport() throws Exception {
    archive[3] ^= 1;
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
    setArchive(new byte[] {1, 2, 3});
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
    setArchive(dump("doan1_review"));
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
    when(storage.head(client, FULL))
        .thenReturn(HeadObjectResponse.builder().contentLength(1L).build());
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
  }

  @Test
  void rejectsChangedPlanOrWrongTarget() throws Exception {
    String plan;
    try (var initial = planner.prepare(ID, PROJECT, UUID)) {
      plan = initial.plan().planId();
    }
    metadata =
        (new String(metadata, StandardCharsets.UTF_8).replace("10:00:01", "10:00:02"))
            .getBytes(StandardCharsets.UTF_8);
    try (var next = planner.prepare(ID, PROJECT, UUID)) {
      RecoveryExecutor.Importer never =
          (file, p) -> {
            throw new AssertionError("import attempted");
          };
      assertThrows(
          IllegalStateException.class, () -> RecoveryExecutor.restore(next, plan, UUID, never));
      assertThrows(
          IllegalStateException.class,
          () -> RecoveryExecutor.restore(next, next.plan().planId(), "wrong", never));
    }
  }

  @Test
  void rejectsUnsafeIdBeforeAccessingR2() {
    assertThrows(IllegalArgumentException.class, () -> planner.prepare("../dump", PROJECT, UUID));
    verify(storage, never()).openClient(anyBoolean());
  }

  @Test
  void verifiesAllTableNamesFlywayAndBusinessCounts() throws Exception {
    try (var ready = planner.prepare(ID, PROJECT, UUID)) {
      var lines = new java.util.ArrayList<String>();
      ready.plan().tables().forEach(table -> lines.add("TABLE\t" + table));
      TABLES.keySet().forEach(db -> lines.add("COUNT\t" + db + "\t2\t1\t0"));
      assertEquals(6, RecoveryExecutor.verify(ready.plan(), lines).size());
      lines.set(lines.size() - 1, "COUNT\tdoan1_review\t2\t1\t1");
      assertThrows(IllegalStateException.class, () -> RecoveryExecutor.verify(ready.plan(), lines));
      lines.removeLast();
      assertThrows(IllegalStateException.class, () -> RecoveryExecutor.verify(ready.plan(), lines));
    }
  }

  @Test
  void separatesLegacyFromCorruptMetadata() throws Exception {
    when(storage.list(client, "metadata/"))
        .thenReturn(List.of(S3Object.builder().key(META).build()));
    metadata = ("{\"backupId\":\"" + ID + "\"}").getBytes(StandardCharsets.UTF_8);
    assertEquals("LEGACY_INCOMPLETE", planner.list().getFirst().status());
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
    verify(storage, never()).download(any(), eq(FULL), any());
  }

  @Test
  void listsOtherEntriesIfOneObjectDisappearsDuringListing() throws Exception {
    String gone = "metadata/doan1-full-20261208T110000Z.json";
    when(storage.list(client, "metadata/"))
        .thenReturn(
            List.of(S3Object.builder().key(gone).build(), S3Object.builder().key(META).build()));
    when(storage.head(client, gone))
        .thenThrow(
            software.amazon.awssdk.services.s3.model.S3Exception.builder().statusCode(404).build());
    var result = planner.list();
    assertEquals("UNAVAILABLE", result.getFirst().status());
    assertEquals("AVAILABLE", result.getLast().status());
  }

  @Test
  void rejectObjectReplacementEvenWhenMetadataContentMatches() throws Exception {
    String plan;
    try (var first = planner.prepare(ID, PROJECT, UUID)) {
      plan = first.plan().planId();
    }
    when(storage.head(client, META))
        .thenReturn(
            HeadObjectResponse.builder()
                .contentLength((long) metadata.length)
                .eTag("replacement")
                .build());
    try (var fresh = planner.prepare(ID, PROJECT, UUID)) {
      assertNotEquals(plan, fresh.plan().planId());
    }
  }

  @Test
  void preservesSnapshotCoordinatesAndRejectsInvalidTypes() throws Exception {
    var mapper = new ObjectMapper();
    var node = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(metadata);
    node.put("binlogStartFile", "doan1-bin.000142").put("binlogStartPosition", 36892);
    metadata = mapper.writeValueAsBytes(node);
    try (var ready = planner.prepare(ID, PROJECT, UUID)) {
      assertEquals("doan1-bin.000142", ready.plan().binlogStartFile());
      assertEquals(36892, ready.plan().binlogStartPosition());
    }
    node.put("binlogStartPosition", 4.5);
    metadata = mapper.writeValueAsBytes(node);
    assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID));
    node.put("schemaVersion", 2);
    metadata = mapper.writeValueAsBytes(node);
    assertEquals(
        "UNSUPPORTED_VERSION",
        assertThrows(IllegalStateException.class, () -> planner.prepare(ID, PROJECT, UUID))
            .getMessage());
  }
}
