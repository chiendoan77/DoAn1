package com.doan1.backup.recovery;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecoveryTargetGuardTests {
  private static final String UUID = "448f69ea-6093-4edb-8435-bcbea1831209";
  private static final String PROJECT = "doan1-dr-test";
  private static final String VALID = "1\t" + UUID + "\tmysql-recovery-doan1-dr-test\troot@%\t0";

  @Test
  void cannotCertifyAnEmptyTargetWithoutFullSchemaVisibility() {
    var error =
        org.junit.jupiter.api.Assertions.assertThrows(
            IllegalStateException.class,
            () ->
                RecoveryTargetGuard.verify(
                    PROJECT,
                    UUID,
                    "1\t" + UUID + "\tmysql-recovery-doan1-dr-test\tdoan1_import@%\t-1",
                    "doan1_import"));
    assertEquals("Cannot verify schema visibility.", error.getMessage());
  }

  @Test
  void pitrNeedsBothRestrictedSessionAndRowReplayPrivileges() {
    var probe = RecoveryTargetGuard.probe("unused", "doan1_import", true).command().getLast();
    org.junit.jupiter.api.Assertions.assertTrue(
        probe.contains("REPLICATION_APPLIER") && probe.contains("SESSION_VARIABLES_ADMIN"));
    String prefix = VALID.replace("root@%", "doan1_import@%") + "\t";
    assertDoesNotThrow(
        () -> RecoveryTargetGuard.verify(PROJECT, UUID, prefix + "2", "doan1_import", true));
    org.junit.jupiter.api.Assertions.assertThrows(
        IllegalStateException.class,
        () -> RecoveryTargetGuard.verify(PROJECT, UUID, prefix + "1", "doan1_import", true));
  }

  @Test
  void acceptsOnlyThePinnedCleanServer() {
    assertDoesNotThrow(() -> RecoveryTargetGuard.verify(PROJECT, UUID, VALID));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "NULL",
        "0\t" + UUID + "\tmysql-recovery-doan1-dr-test\troot@%\t0",
        "1\t00000000-0000-4000-8000-000000000000\tmysql-recovery-doan1-dr-test\troot@%\t0",
        "1\t" + UUID + "\tmysql-recovery-doan1-dr-other\troot@%\t0",
        "1\t" + UUID + "\tmysql-recovery-doan1-dr-test\tbackup@%\t0",
        "1\t" + UUID + "\tmysql-recovery-doan1-dr-test\troot@%\t1",
        VALID + "\n" + VALID
      })
  void rejectsWrongOrNonEmptyTargetBeforeSql(String result) {
    var env =
        Map.of(
            "RECOVERY_PROJECT", PROJECT,
            "RECOVERY_EXPECTED_UUID", UUID,
            "RECOVERY_MYSQL_ROOT_PASSWORD", "sample-db-secret",
            "R2_RESTORE_ACCESS_KEY_ID", "read-id",
            "R2_RESTORE_SECRET_ACCESS_KEY", "sample-read-secret",
            "R2_BUCKET", "dr-test",
            "R2_ACCOUNT_ID", "fixture");
    var commands = new ArrayList<List<String>>();
    int exit =
        RecoveryCli.run(
            new String[] {"recovery", "check"},
            env,
            process -> {
              commands.add(List.copyOf(process.command()));
              return result;
            });
    assertEquals(1, exit);
    assertEquals(1, commands.size());
    var command = commands.getFirst();
    assertEquals(
        List.of(
            "mysql",
            "--no-defaults",
            "--protocol=TCP",
            "--host=mysql-recovery",
            "--port=3306",
            "--user=root",
            "--connect-timeout=5",
            "--batch",
            "--skip-column-names",
            "--execute"),
        command.subList(0, command.size() - 1));
    assertEquals(
        "SELECT GET_LOCK('doan1_recovery', 0), @@server_uuid, @@hostname, CURRENT_USER(), "
            + "IF(EXISTS(SELECT 1 FROM information_schema.user_privileges "
            + "WHERE privilege_type='SHOW DATABASES' AND grantee=CONCAT(QUOTE(SUBSTRING_INDEX(CURRENT_USER(),'@',1)), "
            + "'@', QUOTE(SUBSTRING_INDEX(CURRENT_USER(),'@',-1)))), "
            + "(SELECT COUNT(*) FROM information_schema.schemata "
            + "WHERE schema_name NOT IN ('mysql','sys','information_schema','performance_schema')), -1)",
        command.getLast().strip().replaceAll("\\s+", " "));
  }
}
