package com.doan1.backup.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

@SuppressWarnings("unchecked")
class BackupCompareServiceTests {
  private final MysqlClient mysql = mock(MysqlClient.class);
  private final Clock clock = Clock.systemUTC();
  private final BackupCompareService service =
      new BackupCompareService(null, mysql, new BackupLogBuffer(clock), clock);
  private final Side primary = new Side("primary");
  private final Side recovery = new Side("recovery");

  static String hex(String value) {
    return HexFormat.of().withUpperCase().formatHex(value.getBytes(StandardCharsets.UTF_8));
  }

  static String row(String... values) {
    return String.join(
        "\t",
        Arrays.stream(values)
            .map(value -> value == null ? "N" : hex(value).length() / 2 + ":" + hex(value))
            .toList());
  }

  static class Side {
    final String uuid;
    boolean exists = true;
    boolean moved;
    String columns = "";
    List<String> rows = List.of();
    int scans;

    Side(String uuid) {
      this.uuid = uuid;
    }

    void column(String table, String name, String type, int key) {
      columns += "\n" + hex(table) + "\t" + hex(name) + "\t" + type + "\t" + key + "\t" + hex(type);
    }

    MysqlClient.Cursor query(String sql) {
      Iterator<String> lines;
      if (sql.startsWith("SELECT @@server_uuid")) {
        boolean catalog = sql.contains("information_schema.schemata");
        String head = uuid + "\t0\t1\nbin.000001\t" + (!catalog && moved ? 202 : 101);
        lines = (head + (catalog ? (exists ? "\n1" + columns : "\n0") : "")).lines().iterator();
      } else if (sql.startsWith("SELECT COUNT(*)")) {
        lines = List.of(String.valueOf(rows.size())).iterator();
      } else {
        assertTrue(sql.contains("ORDER BY CAST("));
        scans++;
        lines = rows.iterator();
      }
      return () -> lines.hasNext() ? lines.next() : null;
    }
  }

  @BeforeEach
  void setup() {
    when(mysql.compareQuery(anyBoolean(), anyString(), anyLong()))
        .thenAnswer(
            call -> (call.<Boolean>getArgument(0) ? recovery : primary).query(call.getArgument(1)));
  }

  Map<String, Object> compare(String... names) {
    return service.compare("doan1_identity", List.of(names));
  }

  List<Map<String, Object>> tables(Map<String, Object> result) {
    return (List<Map<String, Object>>) result.get("tables");
  }

  Map<String, Object> first() {
    return tables(compare()).getFirst();
  }

  void users() {
    for (Side side : List.of(primary, recovery)) {
      side.column("users", "id", "int", 1);
      side.column("users", "value", "text", 0);
    }
  }

  @Test
  void reportsTablesFoundOnlyOnRecovery() {
    recovery.column("users", "id", "int", 1);
    primary.column("other", "id", "int", 1);
    var result = compare();
    assertEquals(false, result.get("complete"));
    assertEquals(List.of("other", "users"), result.get("unprocessedTables"));
    assertEquals("RECOVERY", tables(result).get(0).get("missingIn"));
    assertEquals("PRIMARY", tables(result).get(1).get("missingIn"));
    assertEquals("BOTH", tables(compare("ghost")).getFirst().get("missingIn"));
    assertEquals(0, primary.scans + recovery.scans);
  }

  @Test
  void reportsMissingSchemasEvenWithoutAnyTables() {
    primary.exists = false;
    recovery.column("users", "id", "int", 1);
    assertEquals("PRIMARY", compare().get("missingIn"));
    assertEquals("MISSING_TABLE", first().get("status"));
    recovery.exists = false;
    assertEquals("BOTH", compare().get("missingIn"));
    assertEquals(false, compare().get("complete"));
    primary.exists = true;
    assertEquals("RECOVERY", compare().get("missingIn"));
  }

  @Test
  void distinguishesTypeAndKeyChangesBeforeQueryingData() {
    primary.column("users", "id", "int", 1);
    recovery.column("users", "id", "bigint", 1);
    assertEquals("STRUCTURE_DIFFERENT", first().get("status"));
    recovery.columns = "";
    recovery.column("users", "id", "int", 0);
    assertEquals("STRUCTURE_DIFFERENT", first().get("status"));
    assertEquals(0, primary.scans + recovery.scans);
  }

  @Test
  void keylessDuplicatesAreNeverCertified() {
    for (Side side : List.of(primary, recovery)) {
      side.column("items", "value", "text", 0);
      side.rows = List.of(row("a"), row("a"));
    }
    assertEquals("NO_PRIMARY_KEY", first().get("reason"));
    assertEquals(false, compare().get("complete"));
  }

  @Test
  void detectsLateBytesAndDistinguishesNullEmptyAndEscapes() {
    users();
    String text = "\t\n\u0000Đ".repeat(1100);
    primary.rows = List.of(row("1", text + "A"), row("2", null), row("3", ""));
    recovery.rows = List.of(row("1", text + "B"), row("2", ""), row("3", "NULL"));
    var table = first();
    assertEquals("DIFFERENT", table.get("status"));
    assertEquals(false, table.get("checksumEqual"));
    assertEquals(3, table.get("changedCount"));
  }

  @Test
  void binaryAndCompositeKeysRemainDistinctAndSensitiveValuesNeverLeaveTheService() {
    for (Side side : List.of(primary, recovery)) {
      side.column("users", "id", "binary", 1);
      side.column("users", "email", "varchar", 2);
      side.column("users", "phone", "varchar", 3);
      side.column("users", "payload", "json", 0);
      side.column("users", "password", "varchar", 0);
    }
    String id = "a\u0000|bcdefghijklmn";
    recovery.rows =
        List.of(
            row(id, "a", "b|c", "{\"nested\":\"hidden\"}", "deleted-secret"),
            row(id, "z@test", "0999999999", "a", "new"));
    primary.rows =
        List.of(
            row(id, "a|b", "c", "private", "hidden"), row(id, "z@test", "0999999999", "b", "old"));
    var table = first();
    for (String count : List.of("missingCount", "addedCount", "changedCount"))
      assertEquals(1, table.get(count));
    String output = table.toString();
    assertTrue(output.contains("0x" + hex(id) + "|***|***"));
    assertTrue(output.contains("password=***"));
    assertTrue(output.contains("payload=***"));
    for (String value : List.of("hidden", "z@test", "0999999999", "deleted-secret", "a|b", "b|c"))
      assertFalse(output.contains(value));
    assertTrue(BackupCompareService.isSensitiveColumn("API_KEY"));
    assertTrue(BackupCompareService.isSensitiveColumn("refreshToken"));
  }

  @ParameterizedTest
  @ValueSource(ints = {49, 50, 51})
  void previewLimitDoesNotStopComparison(int size) {
    users();
    primary.rows = List.of(row("999", "end"));
    recovery.rows = IntStream.range(100, 100 + size).mapToObj(i -> row("" + i, "deleted")).toList();
    var result = compare();
    var table = tables(result).getFirst();
    assertEquals(true, result.get("complete"));
    assertEquals(size, table.get("missingCount"));
    assertEquals(Math.min(size, 50), ((List<?>) table.get("missingInPrimary")).size());
    assertEquals(size > 50, table.get("truncated"));
    assertEquals(1, table.get("addedCount"));
  }

  @ParameterizedTest
  @ValueSource(ints = {199999, 200000, 200001})
  void rowLimitAndLastRow(int size) {
    users();
    primary.rows =
        new AbstractList<>() {
          public String get(int i) {
            return row("" + (1000000 + i), "a");
          }

          public int size() {
            return size;
          }
        };
    recovery.rows =
        new AbstractList<>() {
          public String get(int i) {
            return i + 1 == size ? row("" + (1000000 + i), "b") : primary.rows.get(i);
          }

          public int size() {
            return size;
          }
        };
    var result = compare();
    var table = tables(result).getFirst();
    if (size > 200000) {
      assertEquals("ROW_LIMIT", table.get("reason"));
      assertEquals(false, result.get("complete"));
      assertEquals(0, primary.scans + recovery.scans);
    } else {
      assertEquals(1, table.get("changedCount"));
      assertEquals(true, result.get("complete"));
    }
  }

  @Test
  void rejectsInvalidInputAndOversizedRequestsBeforeAccess() {
    assertEquals(
        400,
        assertThrows(ResponseStatusException.class, () -> compare("x`; DROP TABLE a;--"))
            .getStatusCode()
            .value());
    assertEquals(
        404,
        assertThrows(ResponseStatusException.class, () -> service.compare("mysql", null))
            .getStatusCode()
            .value());
    assertEquals(
        400,
        assertThrows(
                ResponseStatusException.class,
                () -> compare(Collections.nCopies(101, "users").toArray(String[]::new)))
            .getStatusCode()
            .value());
    verifyNoInteractions(mysql);
    for (int i = 1; i <= 101; i++) {
      primary.column("t" + i, "id", "int", 1);
      if (i == 99 || i == 100) assertEquals(i, compare().get("requestedTableCount"));
    }
    assertEquals(
        400, assertThrows(ResponseStatusException.class, () -> compare()).getStatusCode().value());
  }

  @Test
  void malformedOrIncompleteStreamsCannotReturnSame() {
    users();
    for (String invalid : List.of("N\tN", "1:31", "1:31\t3:AA", "1:31\t1:ZZ")) {
      primary.rows = recovery.rows = List.of(invalid);
      assertEquals("READ_FAILED", first().get("reason"));
    }
    primary.rows = recovery.rows = List.of(row("2", "a"), row("1", "b"));
    assertEquals("READ_FAILED", first().get("reason"));
  }

  @Test
  void marksWritesAndRejectsAnUnavailableServer() {
    users();
    assertEquals("SAME", first().get("status"));
    assertEquals("OBSERVED_STABLE", compare().get("consistency"));
    recovery.moved = true;
    assertEquals("SOURCE_CHANGED", compare().get("reason"));
    assertEquals("SKIPPED", first().get("status"));
    doThrow(new IllegalStateException("hidden"))
        .when(mysql)
        .compareQuery(eq(false), anyString(), anyLong());
    var error = assertThrows(ResponseStatusException.class, () -> compare());
    assertEquals(503, error.getStatusCode().value());
    assertFalse(error.getMessage().contains("hidden"));
  }

  @Test
  void cannotCompareServerToItselfOrCertifyWithoutFinalPosition() {
    users();
    doAnswer(call -> primary.query(call.getArgument(1)))
        .when(mysql)
        .compareQuery(eq(true), anyString(), anyLong());
    assertEquals(
        503, assertThrows(ResponseStatusException.class, () -> compare()).getStatusCode().value());
    doAnswer(
            call -> {
              String sql = call.getArgument(1);
              if (sql.endsWith("SHOW MASTER STATUS;")) throw new IllegalStateException();
              return recovery.query(sql);
            })
        .when(mysql)
        .compareQuery(eq(true), anyString(), anyLong());
    var result = compare();
    assertEquals(false, result.get("complete"));
    assertEquals("UNVERIFIED", result.get("reason"));
    assertEquals("SKIPPED", tables(result).getFirst().get("status"));
  }

  @Test
  void invalidCountsAndTruncatedStreamsAreNotEmptyTables() {
    users();
    primary.rows = List.of(row("1", "before"));
    doAnswer(call -> (MysqlClient.Cursor) () -> null)
        .when(mysql)
        .compareQuery(eq(false), startsWith("SELECT IF("), anyLong());
    assertEquals("READ_FAILED", first().get("reason"));
    doAnswer(call -> (MysqlClient.Cursor) () -> "invalid")
        .when(mysql)
        .compareQuery(eq(false), startsWith("SELECT COUNT(*)"), anyLong());
    assertEquals("READ_FAILED", first().get("reason"));
  }

  @Test
  void timeoutAccountsForTheInterruptedAndRemainingTables() {
    users();
    recovery.column("lost", "id", "int", 1);
    for (Side side : List.of(primary, recovery)) side.column("other", "id", "int", 1);
    doThrow(new MysqlClient.CompareTimeout())
        .when(mysql)
        .compareQuery(eq(true), startsWith("SELECT IF("), anyLong());
    var result = compare("users", "other", "lost");
    assertEquals("TIMEOUT", result.get("reason"));
    assertEquals(false, result.get("complete"));
    assertEquals(0, result.get("comparedTableCount"));
    assertEquals(List.of("users", "other", "lost"), result.get("unprocessedTables"));
    assertEquals("TIMEOUT", tables(result).get(0).get("reason"));
    assertEquals("TIMEOUT", tables(result).get(1).get("reason"));
    assertEquals("MISSING_TABLE", tables(result).get(2).get("status"));
    assertEquals("PRIMARY", tables(result).get(2).get("missingIn"));
    assertEquals(60, BackupCompareService.TIMEOUT_SECONDS);
    assertThrows(MysqlClient.CompareTimeout.class, () -> MysqlClient.remaining(System.nanoTime()));
    assertTrue(MysqlClient.remaining(System.nanoTime() + 1_000_000_000L) > 0);
  }
}
