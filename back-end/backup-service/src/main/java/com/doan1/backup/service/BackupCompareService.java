package com.doan1.backup.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.backup.config.BackupProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class BackupCompareService {
  public static final int MAX_ROWS_PER_TABLE = 200_000;
  public static final int MAX_MISSING_ROWS_PER_TABLE = 50;
  public static final int MAX_TABLES = 100;
  public static final int TIMEOUT_SECONDS = 60;
  private static final List<String> SENSITIVE_COLUMN_PARTS =
      List.of(
          "password",
          "hash",
          "token",
          "secret",
          "salt",
          "otp",
          "refresh",
          "key",
          "email",
          "mail",
          "phone",
          "mobile",
          "tel",
          "payload",
          "json");
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
  private final MysqlClient mysql;
  private final BackupLogBuffer logs;
  private final Clock clock;

  public BackupCompareService(
      BackupProperties properties, MysqlClient mysql, BackupLogBuffer logs, Clock clock) {
    this.mysql = mysql;
    this.logs = logs;
    this.clock = clock;
  }

  public Map<String, Object> compare(String schema, List<String> tables) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
    validateIdentifier("Schema", schema);
    if (!BackupService.DATABASES.contains(schema))
      throw new CodedResponseStatusException(
          HttpStatus.NOT_FOUND, "Không tìm thấy schema dữ liệu.", ErrorCode.NOT_FOUND);
    Set<String> names = new LinkedHashSet<>();
    if (tables != null) {
      checkLimit(tables.size());
      tables.forEach(table -> validateIdentifier("Tên bảng", table));
      names.addAll(tables);
    }

    var results = new ArrayList<Map<String, Object>>();
    String consistency = "UNVERIFIED";
    String missingSchema = null;
    boolean automatic = names.isEmpty();
    boolean catalogReady = false;
    boolean timeout = false;
    try {
      var primary = CompareCatalog.read(mysql, false, schema, deadline);
      if (automatic) names.addAll(primary.tables().keySet());
      var recovery = CompareCatalog.read(mysql, true, schema, deadline);
      if (primary.marker().uuid().equalsIgnoreCase(recovery.marker().uuid())) throw unavailable();
      if (automatic) names.addAll(recovery.tables().keySet());
      checkLimit(names.size());
      catalogReady = true;
      missingSchema = missingIn(primary.exists(), recovery.exists());
      // Record all known gaps before a slow row scan can exhaust the shared deadline.
      for (String name : names) {
        var table = emptyTable(name);
        checkStructure(name, primary, recovery, table);
        results.add(table);
      }
      for (var table : results) {
        if (table.containsKey("status")) continue;
        MysqlClient.remaining(deadline);
        String name = (String) table.get("name");
        try {
          compareTable(schema, name, primary.tables().get(name), deadline, table);
        } catch (IllegalStateException | IllegalArgumentException e) {
          skipped(table, "READ_FAILED", "Không đọc được đầy đủ dữ liệu.");
        }
      }
      var endPrimary = CompareCatalog.finish(mysql, false, deadline);
      var endRecovery = CompareCatalog.finish(mysql, true, deadline);
      if (!primary.marker().equals(endPrimary) || !recovery.marker().equals(endRecovery)) {
        consistency = "SOURCE_CHANGED";
      } else if (endPrimary.position() != null && endRecovery.position() != null) {
        consistency = endPrimary.frozen() && endRecovery.frozen() ? "FROZEN" : "OBSERVED_STABLE";
      }
    } catch (MysqlClient.CompareTimeout expired) {
      timeout = true;
      checkLimit(names.size());
      if (!catalogReady) names.forEach(name -> results.add(emptyTable(name)));
      for (var table : results) {
        if (!table.containsKey("status")) skipped(table, "TIMEOUT", "Hết thời gian 60 giây.");
      }
    } catch (IllegalStateException | IllegalArgumentException failure) {
      if (!catalogReady) throw unavailable();
      // A failed final position check must never certify equality.
    }

    boolean verified = consistency.equals("FROZEN") || consistency.equals("OBSERVED_STABLE");
    var unprocessed = new ArrayList<String>();
    for (var table : results) {
      if (!verified && "SAME".equals(table.get("status"))) {
        skipped(table, consistency, "Chưa xác minh được mốc dữ liệu ổn định.");
      }
      if (!"SAME".equals(table.get("status")) && !"DIFFERENT".equals(table.get("status")))
        unprocessed.add((String) table.get("name"));
    }
    String reason = null;
    if (timeout) reason = "TIMEOUT";
    else if (missingSchema != null) reason = "SCHEMA_MISSING";
    else if (names.isEmpty()) reason = "NO_TABLES";
    else if (!verified) reason = consistency;
    else if (!unprocessed.isEmpty()) reason = "INCOMPLETE";
    if (reason != null)
      logs.append(
          BackupLogBuffer.Source.COMPARE,
          BackupLogBuffer.Level.WARN,
          "COMPARE " + schema + " " + reason);
    var response = new LinkedHashMap<String, Object>();
    response.put("schema", schema);
    response.put("comparedAt", clock.instant().toString());
    response.put("tables", results);
    response.put("complete", reason == null);
    response.put("reason", reason);
    response.put("missingIn", missingSchema);
    response.put("consistency", consistency);
    response.put("requestedTableCount", !catalogReady && automatic ? null : names.size());
    response.put("comparedTableCount", results.size() - unprocessed.size());
    response.put("unprocessedTables", unprocessed);
    return response;
  }

  private static void checkStructure(
      String table, CompareCatalog primary, CompareCatalog recovery, Map<String, Object> result) {
    var left = primary.tables().get(table);
    var right = recovery.tables().get(table);
    String missing = missingIn(left != null, right != null);
    if (missing != null) {
      result.put("status", "MISSING_TABLE");
      result.put("missingIn", missing);
      result.put("reason", "TABLE_MISSING");
      return;
    }
    if (!left.equals(right)) {
      result.put("status", "STRUCTURE_DIFFERENT");
      result.put("reason", "STRUCTURE_DIFFERENT");
      return;
    }
    if (left.isEmpty()
        || !IDENTIFIER.matcher(table).matches()
        || left.stream().anyMatch(c -> !IDENTIFIER.matcher(c.name()).matches())) {
      skipped(result, "UNSUPPORTED_STRUCTURE", "Không xác minh được cấu trúc bảng.");
    }
  }

  private void compareTable(
      String schema,
      String table,
      List<CompareCatalog.Column> columns,
      long deadline,
      Map<String, Object> result) {
    String qualified = "`" + schema + "`.`" + table + "`";
    long primaryRows = count(false, qualified, deadline);
    long recoveryRows = count(true, qualified, deadline);
    result.put("primaryRows", primaryRows);
    result.put("recoveryRows", recoveryRows);
    if (Math.max(primaryRows, recoveryRows) > MAX_ROWS_PER_TABLE) {
      skipped(result, "ROW_LIMIT", "Vượt giới hạn 200.000 dòng mỗi bảng.");
      return;
    }
    var keys = CompareCatalog.keys(columns);
    if (keys.isEmpty()) {
      skipped(result, "NO_PRIMARY_KEY", "Bảng không có khóa chính để đối chiếu từng dòng.");
      return;
    }
    var rows = new CompareRows(columns, keys);
    String select = rows.select(qualified);
    try (var a = mysql.compareQuery(false, select, deadline);
        var b = mysql.compareQuery(true, select, deadline)) {
      rows.merge(a, b, primaryRows, recoveryRows, result);
    }
    if ((int) result.get("missingCount") > 0)
      logs.append(
          BackupLogBuffer.Source.COMPARE,
          BackupLogBuffer.Level.WARN,
          "COMPARE " + schema + "." + table + " thiếu " + result.get("missingCount") + " dòng");
  }

  private long count(boolean recovery, String table, long deadline) {
    try (var cursor = mysql.compareQuery(recovery, "SELECT COUNT(*) FROM " + table, deadline)) {
      long count = Long.parseLong(cursor.next());
      if (count < 0 || cursor.next() != null) throw new IllegalStateException();
      return count;
    }
  }

  private static Map<String, Object> emptyTable(String name) {
    var result = new LinkedHashMap<String, Object>();
    result.put("name", name);
    result.put("primaryRows", null);
    result.put("recoveryRows", null);
    result.put("checksumEqual", null);
    result.put("missingInPrimary", List.of());
    result.put("addedInPrimary", List.of());
    result.put("changed", List.of());
    result.put("truncated", false);
    return result;
  }

  private static void skipped(Map<String, Object> table, String reason, String detail) {
    table.put("status", "SKIPPED");
    table.put("reason", reason);
    table.put("checksumEqual", null);
    table.put("skippedReason", detail);
  }

  private static String missingIn(boolean primary, boolean recovery) {
    if (!primary) return recovery ? "PRIMARY" : "BOTH";
    return recovery ? null : "RECOVERY";
  }

  private static CodedResponseStatusException unavailable() {
    return new CodedResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Không xác minh được hai nguồn MySQL độc lập. Kiểm tra primary và recovery.",
        ErrorCode.UPSTREAM_UNAVAILABLE);
  }

  public static boolean isSensitiveColumn(String column) {
    String lower = column.toLowerCase(Locale.ROOT);
    return SENSITIVE_COLUMN_PARTS.stream().anyMatch(lower::contains);
  }

  private static void checkLimit(int count) {
    if (count > MAX_TABLES)
      throw new CodedResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Chỉ được so sánh tối đa " + MAX_TABLES + " bảng.",
          ErrorCode.VALIDATION_FAILED);
  }

  private static void validateIdentifier(String label, String value) {
    if (value == null || !IDENTIFIER.matcher(value).matches())
      throw new CodedResponseStatusException(
          HttpStatus.BAD_REQUEST, label + " chứa ký tự không hợp lệ.", ErrorCode.VALIDATION_FAILED);
  }
}
