package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.doan1.backup.config.BackupProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;

class BackupDrillTests {
  @TempDir Path dir;
  static final String ID = "doan1-full-20261209T120000Z";
  static final String LOG = "doan1-bin.000001";
  final MysqlClient mysql = mock(MysqlClient.class);
  final RecoverySession session = mock(RecoverySession.class);
  final R2Storage storage = mock(R2Storage.class);
  final ExecutorService executor = mock(ExecutorService.class);
  final ObjectMapper mapper = new ObjectMapper();
  final Clock clock = Clock.systemUTC();
  final Map<String, byte[]> objects = new HashMap<>();
  BackupService.BackupMetadata metadata;
  BackupStateStore state;
  BackupService service;
  String change = "";

  static String column(String table, String name, String type, int key) {
    var hex = HexFormat.of().withUpperCase();
    return hex.formatHex(table.getBytes(StandardCharsets.UTF_8))
        + "\t"
        + hex.formatHex(name.getBytes(StandardCharsets.UTF_8))
        + "\t"
        + type
        + "\t"
        + key
        + "\tAB";
  }

  static MysqlClient.Cursor cursor(String sql, String change, String position) {
    List<String> lines = new ArrayList<>();
    if (sql.startsWith("SELECT @@server_uuid")) {
      lines.add("recovery\t0\t1");
      lines.add(position);
      if (sql.contains("information_schema.schemata")) {
        lines.add("1");
        String db =
            BackupService.DATABASES.stream().filter(sql::contains).findFirst().orElseThrow();
        String main = RecoveryPlanner.IMPORTANT.get(db);
        lines.add(column(main, "id", change.equals("type") ? "bigint" : "int", 1));
        lines.add(column(main, "value", "text", 0));
        lines.add(column("flyway_schema_history", "installed_rank", "int", 1));
        lines.add(column("flyway_schema_history", "version", "varchar", 0));
        if (db.equals("doan1_review"))
          lines.add(column(change.equals("swap") ? "extra" : "aux", "id", "int", 1));
      }
    } else if (sql.startsWith("SELECT COUNT(*)"))
      lines.add(change.equals("failedMigration") ? "0" : "1");
    else if (sql.contains("flyway_schema_history"))
      lines.add(change.equals("flyway") ? "1:31\t1:32" : "1:31\t1:31");
    else if (sql.contains(".`aux`") || sql.contains(".`extra`")) lines.add("1:31");
    else {
      lines.add(change.equals("content") ? "1:31\t1:42" : "1:31\t1:41");
      if (change.equals("count")) lines.add("1:32\t1:41");
    }
    var iterator = lines.iterator();
    return () -> iterator.hasNext() ? iterator.next() : null;
  }

  @BeforeEach
  void setup() throws Exception {
    var properties =
        new BackupProperties(
            dir,
            new BackupProperties.Mysql("mysql", 3306, "backup", "test"),
            new BackupProperties.Recovery("mysql-recovery", 3306, "test"),
            null,
            null);
    state = new BackupStateStore(mapper, properties, clock);
    state.initialize();
    service =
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
    doAnswer(
            call -> {
              call.<Runnable>getArgument(0).run();
              return null;
            })
        .when(executor)
        .execute(any());
    when(mysql.reserveRecovery()).thenReturn(session);
    when(mysql.compareQuery(eq(true), anyString(), anyLong()))
        .thenAnswer(call -> cursor(call.getArgument(1), change, LOG + "\t4"));
    Path gzip = dir.resolve("fixture.gz");
    try (var zip = new GZIPOutputStream(Files.newOutputStream(gzip))) {
      zip.write(dump(LOG, 4).getBytes(StandardCharsets.UTF_8));
    }
    prepareObjects(gzip);
  }

  static String dump(String log, int position) {
    StringBuilder sql =
        new StringBuilder(
            "-- CHANGE MASTER TO MASTER_LOG_FILE='"
                + log
                + "', MASTER_LOG_POS="
                + position
                + ";\n");
    for (String db : BackupService.DATABASES) {
      sql.append(
          "USE `"
              + db
              + "`;\nCREATE TABLE `"
              + RecoveryPlanner.IMPORTANT.get(db)
              + "` (id int);\nCREATE TABLE `flyway_schema_history` (id int);\n");
    }
    sql.append(
        "USE `doan1_review`;\nCREATE TABLE `aux` (id int);\n-- Dump completed on 2026-12-09 12:00:00\n");
    return sql.toString();
  }

  private void prepareObjects(Path gzip) throws Exception {
    metadata =
        new BackupService.BackupMetadata(
            1,
            ID,
            "2026-12-09T12:00:00Z",
            BackupService.sha256(gzip),
            Files.size(gzip),
            BackupService.DATABASES,
            LOG,
            4);
    var actual = DrillEvidence.read(mysql, true, null);
    var proof = new DrillEvidence(1, ID, metadata.sha256(), LOG, 4, DrillEvidence.CONTENT, actual);
    objects.put("metadata/" + ID + ".json", mapper.writeValueAsBytes(metadata));
    objects.put("full/" + ID + ".sql.gz", Files.readAllBytes(gzip));
    objects.put(DrillEvidence.key(ID), mapper.writeValueAsBytes(proof));
    var client = mock(S3Client.class);
    when(storage.openClient(true)).thenReturn(client);
    when(storage.exists(eq(client), anyString()))
        .thenAnswer(call -> objects.containsKey(call.getArgument(1)));
    doAnswer(call -> Files.write(call.getArgument(2), objects.get(call.getArgument(1))))
        .when(storage)
        .download(eq(client), anyString(), any(Path.class));
  }

  Map<String, Object> drill() {
    var job = service.startDrill("admin", ID);
    assertNull(job.get("drillId"));
    var result = service.latestDrill();
    assertEquals(job.get("jobId"), result.get("jobId"));
    assertNotEquals(job.get("jobId"), result.get("drillId"));
    assertEquals("NOT_RUN", result.get("PITR_REPLAY"));
    assertNotNull(result.get("durationMs"));
    return result;
  }

  @Test
  void cleanupOnSuccessAndFailurePreservesAuditAndInvestigation() throws Exception {
    assertEquals("PASS", drill().get("status"));
    try (var paths = Files.list(state.workDir())) {
      assertEquals(0, paths.count());
    }
    String privateData = "private@example.test";
    doThrow(new IllegalStateException(privateData)).when(session).replace(any());
    assertEquals("FAIL", drill().get("status"));
    try (var paths = Files.list(state.workDir())) {
      assertEquals(0, paths.count());
    }
    for (var name : List.of("status.json", "audit.jsonl", "drill-history.jsonl")) {
      assertFalse(Files.readString(dir.resolve(name)).contains(privateData));
    }
  }

  @Test
  void privateDetailsDoNotReachAdminStatusOrFailureAudit() throws Exception {
    var secret = "private@example.test";
    state.updateStatus(Map.of("lastBinlogArchiveError", secret));
    assertFalse(service.status().toString().contains(secret));
    doThrow(new java.util.concurrent.RejectedExecutionException(secret))
        .when(executor)
        .execute(any());
    assertThrows(
        java.util.concurrent.RejectedExecutionException.class,
        () -> service.startFullBackup("admin"));
    assertFalse(Files.readString(dir.resolve("audit.jsonl")).contains(secret));
    assertEquals(
        "BINLOG_NAME_CONFLICT",
        BackupService.message(new IllegalStateException("BINLOG_NAME_CONFLICT " + secret)));
  }

  @Test
  void verifiesOfflineAndPreservesHistoryWithoutCallingLivePrimary() throws Exception {
    var first = drill();
    assertEquals("PASS", first.get("FULL_RESTORE"));
    assertEquals(13, first.get("verifiedTables"));
    assertEquals("SNAPSHOT_CONTENT", first.get("verificationLevel"));
    verify(storage, times(1)).download(any(), eq("full/" + ID + ".sql.gz"), any());
    objects.remove(DrillEvidence.key(ID));
    var legacy = drill();
    assertEquals("PARTIAL", legacy.get("status"));
    assertEquals("INVENTORY_ONLY", legacy.get("verificationLevel"));
    assertNotEquals(first.get("drillId"), legacy.get("drillId"));
    assertEquals(2, Files.readAllLines(dir.resolve("drill-history.jsonl")).size());
    verify(mysql, never()).query(anyString());
    verify(mysql, never()).compareQuery(eq(false), anyString(), anyLong());
  }

  @ParameterizedTest
  @CsvSource({
    "swap,TABLE_INVENTORY",
    "content,CONTENT",
    "count,ROW_COUNT",
    "type,STRUCTURE",
    "flyway,FLYWAY"
  })
  void importAloneCannotPass(String scenario, String mismatch) {
    change = scenario;
    var result = drill();
    assertEquals("FAIL", result.get("FULL_RESTORE"));
    assertEquals(true, result.get("imported"));
    assertEquals("VERIFY", result.get("failedStep"));
    assertEquals(mismatch, result.get("mismatch"));
    assertEquals("FAILED", service.status().get("operationStatus"));
  }

  @Test
  void failedMigrationAndHistoricalPassCannotBeCertified() throws Exception {
    state.updateStatus(Map.of("lastDrill", Map.of("status", "PASS", "drillId", "old")));
    assertEquals("PARTIAL", service.latestDrill().get("status"));
    change = "failedMigration";
    assertEquals("FAIL", drill().get("status"));
  }

  @Test
  void mismatchedSnapshotStopsBeforeReplacement() throws Exception {
    var invalid =
        new DrillEvidence(1, ID, metadata.sha256(), LOG, 5, DrillEvidence.LIMITED, Map.of());
    objects.put(DrillEvidence.key(ID), mapper.writeValueAsBytes(invalid));
    var result = drill();
    assertEquals("EVIDENCE", result.get("failedStep"));
    assertEquals(false, result.get("imported"));
    verify(session, never()).replace(any());
  }

  @Test
  void movingPrimaryNeverAttachesCurrentRowsToHistoricalBackup() {
    var before = new CompareCatalog.Marker("source", false, LOG + ":5");
    var evidence = DrillEvidence.capture(mysql, metadata, before);
    assertEquals(DrillEvidence.LIMITED, evidence.scope());
    assertTrue(evidence.tables().isEmpty());
    var same = new CompareCatalog.Marker("recovery", false, LOG + ":4");
    when(mysql.compareQuery(eq(false), anyString(), anyLong()))
        .thenAnswer(call -> cursor(call.getArgument(1), change, LOG + "\t4"));
    assertEquals(DrillEvidence.CONTENT, DrillEvidence.capture(mysql, metadata, same).scope());
    doThrow(new IllegalStateException())
        .when(mysql)
        .compareQuery(eq(false), endsWith("SHOW MASTER STATUS;"), anyLong());
    assertEquals(DrillEvidence.LIMITED, DrillEvidence.capture(mysql, metadata, same).scope());
  }

  @Test
  void restartCannotResurfaceAnOlderPassAsTheLatestResult() throws Exception {
    assertEquals("PASS", drill().get("status"));
    state.updateStatus(
        Map.of(
            "operation",
            "drill_restore",
            "operationId",
            "interrupted",
            "operationStatus",
            "RUNNING",
            "operationPhase",
            "IMPORT"));
    state.initialize();
    var result = service.latestDrill();
    assertEquals("interrupted", result.get("jobId"));
    assertEquals("FAIL", result.get("status"));
    assertEquals("IMPORT", result.get("failedStep"));
    assertEquals("NOT_RUN", result.get("PITR_REPLAY"));
    state.initialize();
    assertEquals(2, Files.readAllLines(dir.resolve("drill-history.jsonl")).size());
  }

  @Test
  void rejectedJobCannotLeaveRunningOrReuseOldResult() throws Exception {
    assertEquals("PASS", drill().get("status"));
    doThrow(new java.util.concurrent.RejectedExecutionException()).when(executor).execute(any());
    assertThrows(
        java.util.concurrent.RejectedExecutionException.class,
        () -> service.startFullBackup("admin"));
    var failed = service.status();
    assertEquals("FAILED", failed.get("operationStatus"));
    assertNull(failed.get("operationResult"));
    assertNotNull(failed.get("operationCompletedAt"));
    assertNotNull(failed.get("lastBackupErrorAt"));
    doAnswer(
            call -> {
              call.<Runnable>getArgument(0).run();
              return null;
            })
        .when(executor)
        .execute(any());
    assertEquals("PASS", drill().get("status"));
    assertEquals("SUCCEEDED", service.status().get("operationStatus"));
    assertNull(service.status().get("operationError"));
    assertEquals(failed.get("lastBackupErrorAt"), service.status().get("lastBackupErrorAt"));
  }

  @Test
  void holdAndBusyJobPreventReplacement() throws Exception {
    Path hold = Files.createFile(dir.resolve("recovery-investigation.lock"));
    assertEquals(
        409,
        assertThrows(ResponseStatusException.class, () -> service.startDrill("admin", ID))
            .getStatusCode()
            .value());
    verify(mysql, never()).reserveRecovery();
    Files.delete(hold);
    doNothing().when(executor).execute(any());
    var accepted = service.startDrill("admin", ID);
    assertEquals("RUNNING", service.latestDrill().get("status"));
    assertEquals(accepted.get("jobId"), service.latestDrill().get("jobId"));
    assertEquals(
        409,
        assertThrows(ResponseStatusException.class, () -> service.startDrill("admin", ID))
            .getStatusCode()
            .value());
    verify(session, never()).replace(any());
  }
}
