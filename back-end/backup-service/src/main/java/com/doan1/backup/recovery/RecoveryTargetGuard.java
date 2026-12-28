package com.doan1.backup.recovery;

import com.doan1.backup.service.MysqlClient;
import com.doan1.backup.service.RecoveryAudit;
import com.doan1.backup.service.RecoveryPlanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class RecoveryTargetGuard {
  static final String HOST = "mysql-recovery";
  static final String IMPORT_USER = "doan1_import";

  // SCHEMATA alone can hide databases from a restricted account. Require global visibility.
  private static final String CHECK_SQL =
      """
      SELECT GET_LOCK('doan1_recovery', 0), @@server_uuid, @@hostname, CURRENT_USER(),
        IF(EXISTS(SELECT 1 FROM information_schema.user_privileges
          WHERE privilege_type='SHOW DATABASES' AND grantee=CONCAT(QUOTE(SUBSTRING_INDEX(CURRENT_USER(),'@',1)),
            '@', QUOTE(SUBSTRING_INDEX(CURRENT_USER(),'@',-1)))),
          (SELECT COUNT(*) FROM information_schema.schemata
           WHERE schema_name NOT IN ('mysql','sys','information_schema','performance_schema')), -1)
      """;

  private RecoveryTargetGuard() {}

  private static String checkSql(boolean pitr) {
    if (!pitr) return CHECK_SQL;
    return CHECK_SQL
        + """
        ,(SELECT COUNT(*) FROM information_schema.user_privileges
          WHERE grantee=CONCAT(QUOTE('doan1_import'),'@',QUOTE('%'))
          AND privilege_type IN ('REPLICATION_APPLIER','SESSION_VARIABLES_ADMIN'))
        """;
  }

  static ProcessBuilder probe(String password, String user, boolean pitr) {
    ProcessBuilder mysql = connection(password, user);
    mysql.command().addAll(java.util.List.of("--execute", checkSql(pitr)));
    return mysql;
  }

  static Map<String, Long> restore(
      String password, Path dump, RecoveryPlanner.Plan plan, RecoveryAudit audit)
      throws IOException, InterruptedException {
    ProcessBuilder mysql = connection(password, IMPORT_USER);
    mysql
        .command()
        .addAll(
            java.util.List.of(
                "--skip-reconnect",
                "--local-infile=0",
                "--binary-mode",
                "--default-character-set=utf8mb4",
                "--unbuffered"));
    return MysqlClient.importPrepared(
        mysql,
        checkSql(plan.replay() != null),
        result ->
            verify(plan.project(), plan.targetUuid(), result, IMPORT_USER, plan.replay() != null),
        dump,
        plan,
        audit);
  }

  private static ProcessBuilder connection(String password, String user) {
    ProcessBuilder mysql =
        new ProcessBuilder(
            "mysql",
            "--no-defaults",
            "--protocol=TCP",
            "--host=" + HOST,
            "--port=3306",
            "--user=" + user,
            "--connect-timeout=5",
            "--batch",
            "--skip-column-names");
    String path = mysql.environment().get("PATH");
    mysql.environment().clear();
    if (path != null) {
      mysql.environment().put("PATH", path);
    }
    mysql.environment().put("MYSQL_PWD", password);
    return mysql.redirectError(ProcessBuilder.Redirect.DISCARD);
  }

  static String execute(ProcessBuilder mysql) throws IOException, InterruptedException {
    Process child = mysql.start();
    try {
      if (!child.waitFor(15, TimeUnit.SECONDS) || child.exitValue() != 0) {
        throw new IOException("MySQL preflight failed");
      }
      return new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
          .stripTrailing();
    } finally {
      child.destroyForcibly();
    }
  }

  static void verify(String project, String expectedUuid, String result) {
    verify(project, expectedUuid, result, "root");
  }

  static void verify(String project, String expectedUuid, String result, String user) {
    verify(project, expectedUuid, result, user, false);
  }

  static void verify(
      String project, String expectedUuid, String result, String user, boolean pitr) {
    String[] fields = result.split("\\t", -1);
    if (fields.length != (pitr ? 6 : 5)) {
      throw new IllegalStateException("Unexpected MySQL response.");
    }
    if (!"1".equals(fields[0])) {
      throw new IllegalStateException("Recovery lock unavailable.");
    }
    if (!expectedUuid.equalsIgnoreCase(fields[1])
        || !(HOST + "-" + project).equals(fields[2])
        || !(user + "@%").equals(fields[3])) {
      throw new IllegalStateException("Server UUID, hostname or account mismatch.");
    }
    if ("-1".equals(fields[4])) {
      throw new IllegalStateException("Cannot verify schema visibility.");
    }
    if (!"0".equals(fields[4])) {
      throw new IllegalStateException("Recovery instance is not empty.");
    }
    if (pitr && !"2".equals(fields[5])) throw new IllegalStateException("Missing PITR privileges.");
  }
}
