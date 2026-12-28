package com.doan1.backup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

/** Only aggregate evidence leaves the worker. Never persist the raw row stream. */
record DrillEvidence(
    int version,
    String backupId,
    String archiveSha256,
    String file,
    long position,
    String scope,
    Map<String, Proof> tables) {
  record Proof(String structure, long rows, String content) {}

  static final String CONTENT = "SNAPSHOT_CONTENT";
  static final String LIMITED = "INVENTORY_ONLY";
  static final String FLYWAY = "flyway_schema_history";
  private static final ObjectMapper JSON = new ObjectMapper();

  static String key(String id) {
    return "verification/" + id + ".json";
  }

  static CompareCatalog.Marker beforeDump(MysqlClient mysql) {
    try {
      return CompareCatalog.finish(mysql, false, System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
    } catch (RuntimeException unavailable) {
      return null;
    }
  }

  static DrillEvidence capture(
      MysqlClient mysql, BackupService.BackupMetadata backup, CompareCatalog.Marker before) {
    Map<String, Proof> proof = Map.of();
    if (before != null
        && (backup.binlogStartFile() + ":" + backup.binlogStartPosition())
            .equals(before.position())) {
      try {
        proof = read(mysql, false, before);
      } catch (RuntimeException unproven) {
        // Do not discard a valid dump just because writes resumed during verification.
        proof = Map.of();
      }
    }
    return new DrillEvidence(
        1,
        backup.backupId(),
        backup.sha256(),
        backup.binlogStartFile(),
        backup.binlogStartPosition(),
        proof.isEmpty() ? LIMITED : CONTENT,
        proof);
  }

  void validate(BackupService.BackupMetadata backup, List<String> inventory) {
    if (version != 1
        || !backup.backupId().equals(backupId)
        || !backup.sha256().equalsIgnoreCase(archiveSha256)
        || !backup.binlogStartFile().equals(file)
        || backup.binlogStartPosition() != position
        || tables == null) throw new IllegalStateException("INVALID_EVIDENCE");
    if (LIMITED.equals(scope) && tables.isEmpty()) return;
    if (!CONTENT.equals(scope)
        || tables.isEmpty()
        || !tables.keySet().equals(java.util.Set.copyOf(inventory)))
      throw new IllegalStateException("INVALID_EVIDENCE");
    for (Proof item : tables.values()) {
      if (item == null
          || item.rows() < 0
          || !item.structure().matches("[0-9a-f]{64}")
          || !item.content().matches("[0-9a-f]{64}"))
        throw new IllegalStateException("INVALID_EVIDENCE");
    }
  }

  static Map<String, Proof> read(
      MysqlClient mysql, boolean recovery, CompareCatalog.Marker expected) {
    long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(recovery ? 15 : 1);
    Map<String, Proof> proofs = new TreeMap<>();
    for (String schema : BackupService.DATABASES) {
      var catalog = CompareCatalog.read(mysql, recovery, schema, deadline);
      if (expected == null) expected = catalog.marker();
      if (!expected.equals(catalog.marker()) || expected.position() == null)
        throw new IllegalStateException("UNSTABLE_SOURCE");
      if (!catalog.exists()
          || !catalog.tables().containsKey(FLYWAY)
          || !catalog.tables().containsKey(RecoveryPlanner.IMPORTANT.get(schema)))
        throw new IllegalStateException("MISSING_REQUIRED_TABLE");
      for (var entry : catalog.tables().entrySet()) {
        var columns = entry.getValue();
        if (!entry.getKey().matches("[a-zA-Z0-9_]+")
            || columns.isEmpty()
            || columns.stream().anyMatch(c -> !c.name().matches("[a-zA-Z0-9_]+")))
          throw new IllegalStateException("UNSUPPORTED_TABLE");
        String qualified = "`" + schema + "`.`" + entry.getKey() + "`";
        if (FLYWAY.equals(entry.getKey())) {
          try (var cursor =
              mysql.compareQuery(
                  recovery,
                  "SELECT COUNT(*)>0 AND COUNT(*)=SUM(success=1) FROM " + qualified,
                  deadline)) {
            if (!"1".equals(cursor.next()) || cursor.next() != null)
              throw new IllegalStateException("FLYWAY_INVALID");
          }
        }
        var keys = CompareCatalog.keys(columns);
        if (keys.isEmpty()) throw new IllegalStateException("NO_PRIMARY_KEY");
        var digest = sha();
        long count = 0;
        var rows = new CompareRows(columns, keys);
        try (var data = mysql.compareQuery(recovery, rows.orderedSelect(qualified), deadline)) {
          for (String line; (line = data.next()) != null; ) {
            rows.decode(line);
            digest.update(line.getBytes(StandardCharsets.US_ASCII));
            digest.update((byte) '\n');
            count++;
          }
        }
        proofs.put(
            schema + "." + entry.getKey(),
            new Proof(structure(columns), count, HexFormat.of().formatHex(digest.digest())));
      }
    }
    if (!expected.equals(CompareCatalog.finish(mysql, recovery, deadline)))
      throw new IllegalStateException("UNSTABLE_SOURCE");
    return proofs;
  }

  static String mismatch(
      List<String> inventory, DrillEvidence expected, Map<String, Proof> actual) {
    if (!actual.keySet().equals(java.util.Set.copyOf(inventory))) return "TABLE_INVENTORY";
    if (expected == null || !CONTENT.equals(expected.scope)) return null;
    for (String name : inventory) {
      var before = expected.tables.get(name);
      var after = actual.get(name);
      if (!before.structure.equals(after.structure)) return "STRUCTURE";
      if (before.rows != after.rows) return "ROW_COUNT";
      if (!before.content.equals(after.content))
        return name.endsWith("." + FLYWAY) ? "FLYWAY" : "CONTENT";
    }
    return null;
  }

  private static String structure(List<CompareCatalog.Column> columns) {
    try {
      return HexFormat.of().formatHex(sha().digest(JSON.writeValueAsBytes(columns)));
    } catch (java.io.IOException failure) {
      throw new IllegalStateException("INVALID_STRUCTURE");
    }
  }

  private static MessageDigest sha() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
