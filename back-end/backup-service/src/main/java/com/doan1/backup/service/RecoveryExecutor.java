package com.doan1.backup.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

public final class RecoveryExecutor {
  private RecoveryExecutor() {}

  @FunctionalInterface
  public interface Importer {
    Map<String, Long> load(Path sql, RecoveryPlanner.Plan plan)
        throws IOException, InterruptedException;
  }

  public static Map<String, Long> restore(
      RecoveryPlanner.Prepared fresh,
      String confirmedPlan,
      String confirmedTarget,
      Importer importer)
      throws IOException, InterruptedException {
    RecoveryPlanner.Plan plan = fresh.plan();
    if (!plan.planId().equals(confirmedPlan) || !plan.targetUuid().equals(confirmedTarget)) {
      throw new IllegalStateException("PLAN_OR_TARGET_CHANGED");
    }
    return importer.load(fresh.sql(), plan);
  }

  static String verificationSql() {
    // MySQL rejects SET TRANSACTION (without SESSION) inside an uncommitted transaction.
    // Never count rows that would be rolled back on disconnect.
    StringBuilder sql =
        new StringBuilder(
            """
        SET TRANSACTION READ ONLY;
        SELECT 'TABLE',CONCAT(table_schema,'.',table_name) FROM information_schema.tables
          WHERE table_type='BASE TABLE' AND table_schema NOT IN ('mysql','sys','information_schema','performance_schema');
        """);
    RecoveryPlanner.IMPORTANT.forEach(
        (db, table) ->
            sql.append(
                """
        SELECT 'COUNT','%s',(SELECT COUNT(*) FROM `%s`.`%s`),COUNT(*),
          COUNT(*)-COUNT(IF(success=1,1,NULL)) FROM `%s`.flyway_schema_history;
        """
                    .formatted(db, db, table, db)));
    return sql.toString();
  }

  static Map<String, Long> verify(RecoveryPlanner.Plan plan, List<String> lines) {
    var tables = new TreeSet<String>();
    var rows = new TreeMap<String, Long>();
    for (String line : lines) {
      String[] f = line.split("\\t", -1);
      if (f.length == 2 && f[0].equals("TABLE") && tables.add(f[1])) continue;
      if (f.length == 5
          && f[0].equals("COUNT")
          && RecoveryPlanner.IMPORTANT.containsKey(f[1])
          && f[2].matches("[0-9]+")
          && f[3].matches("[1-9][0-9]*")
          && f[4].equals("0")
          && rows.putIfAbsent(
                  f[1] + "." + RecoveryPlanner.IMPORTANT.get(f[1]), Long.parseLong(f[2]))
              == null) continue;
      throw new IllegalStateException("INVALID_DATA_OR_FLYWAY_HISTORY");
    }
    if (!List.copyOf(tables).equals(plan.tables()) || rows.size() != plan.databases().size())
      throw new IllegalStateException("INCOMPLETE_IMPORT");
    return rows;
  }
}
