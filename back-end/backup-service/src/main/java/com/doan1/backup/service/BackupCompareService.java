package com.doan1.backup.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.backup.config.BackupProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class BackupCompareService {
  public static final int MAX_ROWS_PER_TABLE = 200_000;
  public static final int MAX_MISSING_ROWS_PER_TABLE = 50;
  public static final int MAX_TABLES = 100;
  public static final int TIMEOUT_SECONDS = 60;
  public static final List<String> SENSITIVE_COLUMN_PARTS =
      List.of("password", "hash", "token", "secret", "salt", "otp", "refresh", "api_key", "key");

  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
  private static final Map<String, String> EXPECTED_SCHEMAS =
      Map.of(
          "doan1_identity", "doan1_identity",
          "doan1_profile", "doan1_profile",
          "doan1_catalog", "doan1_catalog",
          "doan1_booking", "doan1_booking",
          "doan1_notification", "doan1_notification",
          "doan1_review", "doan1_review");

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
    validateIdentifier("Schema", schema);
    if (!EXPECTED_SCHEMAS.containsKey(schema)) {
      throw new CodedResponseStatusException(
          HttpStatus.NOT_FOUND, "Không tìm thấy schema dữ liệu.", ErrorCode.NOT_FOUND);
    }
    if (!schemaExists(schema)) {
      throw new CodedResponseStatusException(
          HttpStatus.NOT_FOUND, "Không tìm thấy schema dữ liệu.", ErrorCode.NOT_FOUND);
    }
    if (tables == null || tables.isEmpty()) {
      tables = listTables(schema);
    }
    if (tables.size() > MAX_TABLES) {
      throw new CodedResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Chỉ được so sánh tối đa " + MAX_TABLES + " bảng.",
          ErrorCode.VALIDATION_FAILED);
    }

    long deadline = System.nanoTime() + (long) TIMEOUT_SECONDS * 1_000_000_000L;
    List<Map<String, Object>> tableResults = new ArrayList<>();
    for (String table : tables) {
      if (System.nanoTime() > deadline) {
        break;
      }
      validateIdentifier("Tên bảng", table);
      tableResults.add(compareTable(schema, table));
    }
    if (System.nanoTime() > deadline && tableResults.size() < tables.size()) {
      logs.append(
          BackupLogBuffer.Source.COMPARE,
          BackupLogBuffer.Level.WARN,
          "COMPARE " + schema + ": hết thời gian 60 giây");
    }

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("schema", schema);
    response.put("comparedAt", clock.instant().toString());
    response.put("tables", tableResults);
    return response;
  }

  private Map<String, Object> compareTable(String schema, String table) {
    long primaryRows =
        parseCount(mysql.query("SELECT COUNT(*) FROM `" + schema + "`.`" + table + "`"));
    long recoveryRows =
        parseCount(mysql.queryRecovery("SELECT COUNT(*) FROM `" + schema + "`.`" + table + "`"));

    List<String> columns = listColumns(schema, table);
    List<String> primaryKeys = listPrimaryKeys(schema, table);

    String checksumPrimary = checksum(schema, table, columns, primaryKeys, false);
    String checksumRecovery = checksum(schema, table, columns, primaryKeys, true);
    boolean checksumEqual =
        checksumPrimary != null
            && checksumRecovery != null
            && checksumPrimary.equals(checksumRecovery);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("name", table);
    result.put("primaryRows", primaryRows);
    result.put("recoveryRows", recoveryRows);
    result.put("checksumEqual", checksumEqual);

    if (primaryRows > MAX_ROWS_PER_TABLE || recoveryRows > MAX_ROWS_PER_TABLE) {
      result.put("status", "SKIPPED");
      result.put("missingInPrimary", List.of());
      result.put("addedInPrimary", List.of());
      result.put("changed", List.of());
      result.put("truncated", false);
      result.put(
          "skippedReason",
          "Vượt giới hạn "
              + MAX_ROWS_PER_TABLE
              + " dòng/bảng; mới chỉ so sánh số dòng và checksum.");
      logs.append(
          BackupLogBuffer.Source.COMPARE,
          BackupLogBuffer.Level.WARN,
          "COMPARE " + schema + "." + table + ": bảng quá lớn, đã bỏ qua so sánh dòng");
      return result;
    }

    List<Map<String, Object>> missing = new ArrayList<>();
    List<Map<String, Object>> added = new ArrayList<>();
    List<Map<String, Object>> changed = new ArrayList<>();
    boolean truncated = false;

    if (primaryKeys.isEmpty()) {
      result.put("status", primaryRows == recoveryRows && checksumEqual ? "SAME" : "DIFFERENT");
      result.put("missingInPrimary", missing);
      result.put("addedInPrimary", added);
      result.put("changed", changed);
      result.put("truncated", false);
      result.put("skippedReason", "Bảng không có khóa chính; chỉ so số dòng và checksum.");
      return result;
    }

    Map<String, String[]> primaryRowsByKey =
        loadRowsByKey(schema, table, columns, primaryKeys, false);
    Map<String, String[]> recoveryRowsByKey =
        loadRowsByKey(schema, table, columns, primaryKeys, true);

    for (Map.Entry<String, String[]> recoveryEntry : recoveryRowsByKey.entrySet()) {
      if (!primaryRowsByKey.containsKey(recoveryEntry.getKey())) {
        if (missing.size() >= MAX_MISSING_ROWS_PER_TABLE) {
          truncated = true;
          continue;
        }
        missing.add(
            Map.of(
                "key", recoveryEntry.getKey(),
                "row", sanitizeRow(columns, recoveryEntry.getValue())));
      }
    }
    for (String key : primaryRowsByKey.keySet()) {
      String[] primaryRow = primaryRowsByKey.get(key);
      String[] recoveryRow = recoveryRowsByKey.get(key);
      if (recoveryRow == null) {
        added.add(Map.of("key", key));
      } else {
        List<String> changedColumns = changedColumns(columns, recoveryRow, primaryRow);
        if (!changedColumns.isEmpty()) {
          changed.add(Map.of("key", key, "columns", changedColumns));
        }
      }
    }

    String status =
        missing.isEmpty() && added.isEmpty() && changed.isEmpty() && checksumEqual
            ? "SAME"
            : "DIFFERENT";
    result.put("status", status);
    result.put("missingInPrimary", missing);
    result.put("addedInPrimary", added);
    result.put("changed", changed);
    result.put("truncated", truncated);
    if (!missing.isEmpty()) {
      logs.append(
          BackupLogBuffer.Source.COMPARE,
          BackupLogBuffer.Level.WARN,
          "COMPARE "
              + schema
              + "."
              + table
              + ": thiếu "
              + missing.size()
              + " dòng so với recovery");
    }
    return result;
  }

  private boolean schemaExists(String schema) {
    String count =
        mysql.query(
            "SELECT COUNT(*) FROM information_schema.schemata "
                + "WHERE schema_name='"
                + escapeSql(schema)
                + "'");
    return parseCount(count) > 0;
  }

  private List<String> listTables(String schema) {
    String result =
        mysql.query(
            "SELECT table_name FROM information_schema.tables "
                + "WHERE table_schema='"
                + escapeSql(schema)
                + "' "
                + "AND table_type='BASE TABLE' ORDER BY table_name");
    return parseLines(result);
  }

  private List<String> listColumns(String schema, String table) {
    String result =
        mysql.query(
            "SELECT column_name FROM information_schema.columns "
                + "WHERE table_schema='"
                + escapeSql(schema)
                + "' "
                + "AND table_name='"
                + escapeSql(table)
                + "' ORDER BY ordinal_position");
    return parseLines(result);
  }

  private List<String> listPrimaryKeys(String schema, String table) {
    String result =
        mysql.query(
            "SELECT column_name FROM information_schema.key_column_usage "
                + "WHERE table_schema='"
                + escapeSql(schema)
                + "' "
                + "AND table_name='"
                + escapeSql(table)
                + "' "
                + "AND constraint_name='PRIMARY' ORDER BY ordinal_position");
    return parseLines(result);
  }

  private String checksum(
      String schema, String table, List<String> columns, List<String> keys, boolean recovery) {
    if (columns.isEmpty()) {
      return null;
    }
    String concat =
        columns.stream()
            .map(column -> "`" + column + "`")
            .collect(java.util.stream.Collectors.joining(", CHAR(31), "));
    String order =
        keys.isEmpty()
            ? ""
            : " ORDER BY "
                + keys.stream()
                    .map(key -> "`" + key + "`")
                    .collect(java.util.stream.Collectors.joining(", "));
    String sql =
        "SELECT MD5(GROUP_CONCAT(CONCAT_WS(CHAR(31), "
            + concat
            + ")"
            + order
            + ")) "
            + "FROM `"
            + schema
            + "`.`"
            + table
            + "`";
    return recovery ? mysql.queryRecovery(sql).trim() : mysql.query(sql).trim();
  }

  private Map<String, String[]> loadRowsByKey(
      String schema, String table, List<String> columns, List<String> keys, boolean recovery) {
    String select =
        (keys.isEmpty()
                ? ""
                : keys.stream()
                        .map(key -> "`" + key + "`")
                        .collect(java.util.stream.Collectors.joining(", "))
                    + ", ")
            + columns.stream()
                .map(column -> "`" + column + "`")
                .collect(java.util.stream.Collectors.joining(", "));
    String order =
        keys.isEmpty()
            ? ""
            : " ORDER BY "
                + keys.stream()
                    .map(key -> "`" + key + "`")
                    .collect(java.util.stream.Collectors.joining(", "));
    String sql = "SELECT " + select + " FROM `" + schema + "`.`" + table + "`" + order;
    String output = recovery ? mysql.queryRecovery(sql) : mysql.query(sql);
    Map<String, String[]> result = new LinkedHashMap<>();
    for (String line : output.split("\\R")) {
      if (line.isBlank()) continue;
      String[] parts = line.split("\\t", -1);
      if (parts.length < keys.size() + columns.size()) continue;
      String key = String.join("|", java.util.Arrays.copyOfRange(parts, 0, keys.size()));
      String[] values = java.util.Arrays.copyOfRange(parts, keys.size(), parts.length);
      result.put(key, values);
    }
    return result;
  }

  public static Map<String, Object> sanitizeRow(List<String> columns, String[] values) {
    Map<String, Object> row = new LinkedHashMap<>();
    for (int index = 0; index < columns.size() && index < values.length; index++) {
      row.put(columns.get(index), sanitizeValue(columns.get(index), values[index]));
    }
    return row;
  }

  public static String sanitizeValue(String column, String value) {
    if (isSensitiveColumn(column)) {
      return "***";
    }
    if (value == null) {
      return null;
    }
    if (value.startsWith("0x") || value.startsWith("blob:")) {
      int bytes =
          value.startsWith("0x")
              ? Math.max(0, (value.length() - 2) / 2)
              : Math.max(0, value.substring(5).length());
      return "[binary " + bytes + " bytes]";
    }
    return value.length() > 200 ? value.substring(0, 200) : value;
  }

  public static boolean isSensitiveColumn(String column) {
    String lower = column.toLowerCase(Locale.ROOT);
    return SENSITIVE_COLUMN_PARTS.stream().anyMatch(lower::contains);
  }

  private List<String> changedColumns(List<String> columns, String[] recovery, String[] primary) {
    List<String> changed = new ArrayList<>();
    for (int index = 0;
        index < columns.size() && index < recovery.length && index < primary.length;
        index++) {
      if (!java.util.Objects.equals(recovery[index], primary[index])) {
        changed.add(columns.get(index));
      }
    }
    return changed;
  }

  private void validateIdentifier(String label, String value) {
    if (value == null || !IDENTIFIER.matcher(value).matches()) {
      throw new CodedResponseStatusException(
          HttpStatus.BAD_REQUEST, label + " chứa ký tự không hợp lệ.", ErrorCode.VALIDATION_FAILED);
    }
  }

  private long parseCount(String output) {
    if (output == null || output.isBlank()) return 0;
    try {
      return Long.parseLong(output.trim().split("\\R", 2)[0]);
    } catch (NumberFormatException exception) {
      return 0;
    }
  }

  private List<String> parseLines(String output) {
    if (output == null || output.isBlank()) return List.of();
    return java.util.Arrays.stream(output.split("\\R"))
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .toList();
  }

  private String escapeSql(String value) {
    return value.replace("'", "''");
  }
}
