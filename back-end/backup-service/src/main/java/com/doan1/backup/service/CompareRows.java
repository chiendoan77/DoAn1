package com.doan1.backup.service;

import static com.doan1.backup.service.BackupCompareService.MAX_MISSING_ROWS_PER_TABLE;

import com.doan1.backup.service.CompareCatalog.Column;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Merge two strictly ordered streams. Retain only the current pair and bounded previews. */
final class CompareRows {
  private static final Pattern HEX = Pattern.compile("[0-9A-F]*");
  private final List<Column> columns;
  private final int[] keys;
  private final List<Object> missing = new ArrayList<>();
  private final List<Object> added = new ArrayList<>();
  private final List<Object> changed = new ArrayList<>();
  private int missingCount;
  private int addedCount;
  private int changedCount;

  CompareRows(List<Column> columns, List<Column> primaryKey) {
    this.columns = columns;
    this.keys = primaryKey.stream().mapToInt(columns::indexOf).toArray();
  }

  private static String bytes(Column column) {
    return "CAST(`" + column.name() + "` AS BINARY)";
  }

  String select(String table) {
    return orderedSelect(table) + " LIMIT " + (BackupCompareService.MAX_ROWS_PER_TABLE + 1);
  }

  String orderedSelect(String table) {
    String projection =
        columns.stream()
            .map(
                column -> {
                  String value = bytes(column);
                  return "IF("
                      + value
                      + " IS NULL,'N',CONCAT(OCTET_LENGTH("
                      + value
                      + "),':',HEX("
                      + value
                      + ")))";
                })
            .collect(Collectors.joining(","));
    String order =
        Arrays.stream(keys).mapToObj(i -> bytes(columns.get(i))).collect(Collectors.joining(","));
    return "SELECT " + projection + " FROM " + table + " ORDER BY " + order;
  }

  private final class Stream {
    final MysqlClient.Cursor cursor;
    final long expected;
    long count;
    String[] row;

    Stream(MysqlClient.Cursor cursor, long expected) {
      this.cursor = cursor;
      this.expected = expected;
      advance();
    }

    void advance() {
      String line = cursor.next();
      if (line == null) {
        if (count != expected) throw new IllegalStateException();
        row = null;
        return;
      }
      if (++count > expected) throw new IllegalStateException();
      String[] values = decode(line);
      if (row != null && compareKey(row, values) >= 0) throw new IllegalStateException();
      row = values;
    }
  }

  String[] decode(String line) {
    String[] values = line.split("\\t", -1);
    if (values.length != columns.size()) throw new IllegalStateException();
    for (int i = 0; i < values.length; i++) {
      String field = values[i];
      if ("N".equals(field)) {
        if (columns.get(i).keyOrder() != 0) throw new IllegalStateException();
        values[i] = null;
      } else {
        int split = field.indexOf(':');
        if (split < 1) throw new IllegalStateException();
        String hex = field.substring(split + 1);
        if (2L * Integer.parseInt(field, 0, split, 10) != hex.length()
            || !HEX.matcher(hex).matches()) throw new IllegalStateException();
        values[i] = hex;
      }
    }
    return values;
  }

  private int compareKey(String[] left, String[] right) {
    if (left == null) return 1;
    if (right == null) return -1;
    for (int key : keys) {
      int order = left[key].compareTo(right[key]);
      if (order != 0) return order;
    }
    return 0;
  }

  void merge(
      MysqlClient.Cursor primary,
      MysqlClient.Cursor recovery,
      long primaryCount,
      long recoveryCount,
      Map<String, Object> result) {
    var left = new Stream(primary, primaryCount);
    var right = new Stream(recovery, recoveryCount);
    while (left.row != null || right.row != null) {
      int order = compareKey(left.row, right.row);
      if (order > 0) {
        if (++missingCount <= MAX_MISSING_ROWS_PER_TABLE)
          missing.add(Map.of("key", key(right.row), "row", preview(right.row)));
        right.advance();
      } else if (order < 0) {
        if (++addedCount <= MAX_MISSING_ROWS_PER_TABLE) added.add(Map.of("key", key(left.row)));
        left.advance();
      } else {
        if (!Arrays.equals(left.row, right.row) && ++changedCount <= MAX_MISSING_ROWS_PER_TABLE) {
          List<String> names = new ArrayList<>();
          for (int i = 0; i < columns.size(); i++) {
            if (!Objects.equals(left.row[i], right.row[i])) names.add(columns.get(i).name());
          }
          changed.add(Map.of("key", key(left.row), "columns", names));
        }
        left.advance();
        right.advance();
      }
    }
    boolean same = missingCount + addedCount + changedCount == 0;
    result.put("status", same ? "SAME" : "DIFFERENT");
    result.put("checksumEqual", same);
    result.put("missingCount", missingCount);
    result.put("addedCount", addedCount);
    result.put("changedCount", changedCount);
    result.put("missingInPrimary", missing);
    result.put("addedInPrimary", added);
    result.put("changed", changed);
    result.put(
        "truncated",
        missingCount > missing.size()
            || addedCount > added.size()
            || changedCount > changed.size());
  }

  private String key(String[] row) {
    return Arrays.stream(keys)
        .mapToObj(i -> display(columns.get(i), row[i]))
        .collect(Collectors.joining("|"));
  }

  private Map<String, String> preview(String[] row) {
    var preview = new LinkedHashMap<String, String>();
    for (int i = 0; i < columns.size(); i++) {
      Column column = columns.get(i);
      preview.put(column.name(), display(column, row[i]));
    }
    return preview;
  }

  // Deny by default, including free text, composite key parts, JSON and payloads.
  private String display(Column column, String hex) {
    if (BackupCompareService.isSensitiveColumn(column.name())
        || !column.name().matches("(?i)((account|provider|package|booking|review|event)_)?id"))
      return "***";
    if (hex == null) return null;
    if (column.type().equals("binary") && hex.length() == 32) return "0x" + hex;
    if (hex.length() > 40 || !column.type().matches("tinyint|smallint|mediumint|int|bigint"))
      return "***";
    String value = new String(HexFormat.of().parseHex(hex), StandardCharsets.US_ASCII);
    return value.matches("-?[0-9]+") ? value : "***";
  }
}
