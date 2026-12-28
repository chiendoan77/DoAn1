package com.doan1.backup.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Only metadata is kept in memory. Identifiers in the CLI protocol are encoded as hex. */
record CompareCatalog(Marker marker, boolean exists, Map<String, List<Column>> tables) {
  record Column(String name, String type, int keyOrder, String definition) {}

  record Marker(String uuid, boolean frozen, String position) {}

  private static final String MARK =
      "SELECT @@server_uuid,@@GLOBAL.super_read_only,@@GLOBAL.log_bin; SHOW MASTER STATUS;";

  private static final String INVENTORY =
      """
      SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='%1$s';
      SELECT HEX(t.table_name), HEX(c.column_name), c.data_type, COALESCE(k.ordinal_position,0),
             HEX(JSON_ARRAY(t.engine,t.table_collation,c.column_type,c.is_nullable,c.column_default,
                            c.character_set_name,c.collation_name,c.extra,c.generation_expression))
      FROM information_schema.tables t
      LEFT JOIN information_schema.columns c
        ON c.table_schema=t.table_schema AND c.table_name=t.table_name
      LEFT JOIN information_schema.key_column_usage k
        ON k.table_schema=c.table_schema AND k.table_name=c.table_name
        AND k.column_name=c.column_name AND k.constraint_name='PRIMARY'
      WHERE t.table_schema='%1$s' AND t.table_type='BASE TABLE'
      ORDER BY BINARY t.table_name,c.ordinal_position
      """;

  static CompareCatalog read(MysqlClient mysql, boolean recovery, String schema, long deadline) {
    try (var cursor = mysql.compareQuery(recovery, MARK + INVENTORY.formatted(schema), deadline)) {
      Marker marker = readMarker(cursor);
      String count = cursor.next();
      if (!"0".equals(count) && !"1".equals(count)) throw new IllegalStateException();
      var tables = new LinkedHashMap<String, List<Column>>();
      for (String line; (line = cursor.next()) != null; ) {
        String[] fields = line.split("\\t", -1);
        if (fields.length != 5 || "0".equals(count)) throw new IllegalStateException();
        var columns = tables.computeIfAbsent(decode(fields[0]), ignored -> new ArrayList<>());
        if (!"NULL".equals(fields[1])) {
          if (fields[4].isEmpty() || fields[4].equals("NULL")) throw new IllegalStateException();
          columns.add(
              new Column(decode(fields[1]), fields[2], Integer.parseInt(fields[3]), fields[4]));
        }
      }
      return new CompareCatalog(marker, "1".equals(count), tables);
    }
  }

  static Marker finish(MysqlClient mysql, boolean recovery, long deadline) {
    try (var cursor = mysql.compareQuery(recovery, MARK, deadline)) {
      Marker result = readMarker(cursor);
      if (cursor.next() != null) throw new IllegalStateException();
      return result;
    }
  }

  private static Marker readMarker(MysqlClient.Cursor cursor) {
    String[] header = fields(cursor.next());
    if (header.length != 3 || header[0].isBlank()) throw new IllegalStateException();
    String position = null;
    if ("1".equals(header[2])) {
      String[] log = fields(cursor.next());
      if (log.length < 2 || log[0].isBlank() || !log[1].matches("[0-9]+"))
        throw new IllegalStateException();
      position = log[0] + ":" + log[1];
    }
    return new Marker(header[0], "1".equals(header[1]), position);
  }

  private static String[] fields(String line) {
    if (line == null) throw new IllegalStateException();
    return line.split("\\t", -1);
  }

  private static String decode(String value) {
    return new String(HexFormat.of().parseHex(value), StandardCharsets.UTF_8);
  }

  static List<Column> keys(List<Column> columns) {
    return columns.stream()
        .filter(c -> c.keyOrder() > 0)
        .sorted(Comparator.comparingInt(Column::keyOrder))
        .toList();
  }
}
