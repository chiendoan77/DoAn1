package com.doan1.backup.recovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.backup.BackupServiceApplication;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecoveryCliTests {
  private static final RecoveryCli.MysqlRunner NO_CONNECTION =
      command -> {
        throw new AssertionError("Invalid configuration must not contact MySQL");
      };
  private static final String[] CHECK = {"recovery", "check"};
  private static final String UUID = "448f69ea-6093-4edb-8435-bcbea1831209";
  private final Map<String, String> env =
      new HashMap<>(
          Map.of(
              "RECOVERY_MYSQL_ROOT_PASSWORD", "sample-db-secret",
              "RECOVERY_PROJECT", "doan1-dr-test",
              "RECOVERY_EXPECTED_UUID", UUID,
              "R2_RESTORE_ACCESS_KEY_ID", "sample-id",
              "R2_RESTORE_SECRET_ACCESS_KEY", "sample-read-secret",
              "R2_BUCKET", "dr-fixture",
              "R2_ACCOUNT_ID", "sample-account"));

  @Test
  void startsWithoutPrimaryJwtOrWriterCredentials() {
    assertEquals(
        0,
        RecoveryCli.run(
            CHECK,
            env,
            command -> {
              assertEquals("sample-db-secret", command.environment().get("MYSQL_PWD"));
              assertFalse(command.environment().containsKey("R2_RESTORE_SECRET_ACCESS_KEY"));
              assertFalse(command.command().toString().contains("sample-db-secret"));
              return "1\t" + UUID + "\tmysql-recovery-doan1-dr-test\troot@%\t0";
            }));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "R2_RESTORE_ACCESS_KEY_ID",
        "R2_RESTORE_SECRET_ACCESS_KEY",
        "R2_BUCKET",
        "R2_ACCOUNT_ID",
        "RECOVERY_MYSQL_ROOT_PASSWORD",
        "RECOVERY_EXPECTED_UUID",
        "RECOVERY_PROJECT"
      })
  void refusesMissingSettingsBeforeConnecting(String name) {
    env.put(name, " ");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
  }

  @Test
  void rejectsWriterInRecoveryEnvironmentEvenWithReaderPresent() {
    env.put("R2_ACCESS_KEY_ID", "writer");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
    env.remove("R2_ACCESS_KEY_ID");
    env.put("R2_SECRET_ACCESS_KEY", "writer-secret");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
  }

  @Test
  void neverFallsBackToWriterCredentials() {
    env.remove("R2_RESTORE_ACCESS_KEY_ID");
    env.remove("R2_RESTORE_SECRET_ACCESS_KEY");
    env.put("R2_ACCESS_KEY_ID", "writer");
    env.put("R2_SECRET_ACCESS_KEY", "secret");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
  }

  @Test
  void acceptsExplicitEndpointAndReportsUnavailableTarget() {
    env.remove("R2_ACCOUNT_ID");
    env.put("R2_ENDPOINT", "https://storage.example.test");
    assertEquals(
        1,
        RecoveryCli.run(
            CHECK,
            env,
            command -> {
              throw new java.io.IOException("internal details");
            }));
  }

  @Test
  void neverAcceptsHostOrRestoreCommands() {
    assertEquals(
        2, RecoveryCli.run(new String[] {"recovery", "check", "--host=mysql"}, env, NO_CONNECTION));
    assertEquals(2, RecoveryCli.run(new String[] {"recovery", "restore"}, env, NO_CONNECTION));
    env.put("RECOVERY_MYSQL_HOST", "mysql");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
  }

  @Test
  void refusesNormalComposeProjectMalformedUuidAndInsecureEndpoint() {
    env.put("RECOVERY_PROJECT", "doan1");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
    env.put("RECOVERY_PROJECT", "doan1-dr-test");
    env.put("RECOVERY_EXPECTED_UUID", "1-2-3-4-5");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
    env.put("RECOVERY_EXPECTED_UUID", UUID);
    env.put("R2_ENDPOINT", "http://example.test");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
    env.put("R2_ENDPOINT", "https://example.test/?token=not-allowed");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
    env.remove("R2_ENDPOINT");
    env.put("R2_ACCOUNT_ID", "bad.example.test/path");
    assertEquals(2, RecoveryCli.run(CHECK, env, NO_CONNECTION));
  }

  @Test
  void pitrRequiresExplicitCutoffAndMatchingConfirmation() {
    String id = "doan1-full-20261208T100000Z";
    String[] plan = {"recovery", "plan", "PITR", id, "--target", "doan1-bin.000005:656"};
    env.put("RECOVERY_MYSQL_IMPORT_PASSWORD", "fixture-import");
    assertEquals(2, RecoveryCli.run(plan, env, NO_CONNECTION));
    env.put("RECOVERY_PITR_ENABLED", "true");
    assertEquals(
        1,
        RecoveryCli.run(
            plan, env, cmd -> "0\t" + UUID + "\tmysql-recovery-doan1-dr-test\tdoan1_import@%\t0"));
    plan[5] = "2026-12-26T19:46:01";
    assertEquals(2, RecoveryCli.run(plan, env, NO_CONNECTION));
    assertEquals(
        2,
        RecoveryCli.run(
            new String[] {
              "recovery",
              "restore",
              "PITR",
              id,
              "--target",
              "2026-12-26T19:46:01Z",
              "--confirm-plan",
              "b".repeat(64),
              "--confirm-target",
              "448f69ea-6093-4edb-8435-bcbea1831210"
            },
            env,
            NO_CONNECTION));
  }

  @Test
  void fullOnlyRequiresExplicitModePlanAndPinnedUuid() {
    env.put("RECOVERY_MYSQL_IMPORT_PASSWORD", "fixture-import");
    String id = "doan1-full-20261208T100000Z";
    assertEquals(
        2,
        RecoveryCli.run(new String[] {"recovery", "restore", "FULL_ONLY", id}, env, NO_CONNECTION));
    assertEquals(
        2, RecoveryCli.run(new String[] {"recovery", "plan", "PITR", id}, env, NO_CONNECTION));
    assertEquals(
        2,
        RecoveryCli.run(
            new String[] {
              "recovery",
              "restore",
              "FULL_ONLY",
              id,
              "--confirm-plan",
              "a".repeat(64),
              "--confirm-target",
              "448f69ea-6093-4edb-8435-bcbea1831210"
            },
            env,
            NO_CONNECTION));
    assertEquals(
        1,
        RecoveryCli.run(
            new String[] {"recovery", "plan", "FULL_ONLY", id},
            env,
            cmd -> {
              assertTrue(cmd.command().contains("--user=doan1_import"));
              assertEquals("fixture-import", cmd.environment().get("MYSQL_PWD"));
              return "0\t" + UUID + "\tmysql-recovery-doan1-dr-test\tdoan1_import@%\t0";
            }));
  }

  @Test
  @org.junit.jupiter.api.extension.ExtendWith(
      org.springframework.boot.test.system.OutputCaptureExtension.class)
  void hidesUnexpectedDiagnosticsAndPreservesDrillReasons(
      org.springframework.boot.test.system.CapturedOutput output) {
    String secret = "example-private-value@example.test";
    for (RuntimeException failure :
        java.util.List.of(
            new IllegalStateException(secret),
            new IllegalArgumentException(secret),
            new RuntimeException(secret),
            new IllegalStateException("BINLOG_SHA256_MISMATCH " + secret))) {
      assertNotEquals(
          0,
          RecoveryCli.run(
              CHECK,
              env,
              cmd -> {
                throw failure;
              }));
    }
    assertFalse(output.getAll().contains(secret));
    for (String reason :
        java.util.List.of(
            "Recovery lock unavailable.",
            "MISSING_START doan1-bin.000004 lastVerified=snapshot; choose an earlier position or FULL_ONLY.",
            "BINLOG_GAP_OR_UNPROVEN_TARGET doan1-bin.000005 lastVerified=doan1-bin.000004:375@2026-12-27T19:46:01.109858Z; choose an earlier position or FULL_ONLY.",
            "AMBIGUOUS_SECOND. Choose a verified position: doan1-bin.000004:375 or doan1-bin.000004:651",
            "BINLOG_SHA256_MISMATCH doan1-bin.000004",
            "PLAN_OR_TARGET_CHANGED")) {
      assertEquals(
          1,
          RecoveryCli.run(
              CHECK,
              env,
              cmd -> {
                throw new IllegalStateException(reason);
              }));
      assertTrue(output.getErr().contains(reason));
    }
  }

  @Test
  void missingConfigurationExitsBeforeStartingSpring(@TempDir Path dir) throws Exception {
    Path output = dir.resolve("output.txt");
    ProcessBuilder builder =
        new ProcessBuilder(
                ProcessHandle.current().info().command().orElseThrow(),
                "-cp",
                System.getProperty("java.class.path"),
                BackupServiceApplication.class.getName(),
                "recovery",
                "check")
            .directory(dir.toFile())
            .redirectErrorStream(true)
            .redirectOutput(output.toFile());
    builder.environment().clear();
    Process process = builder.start();
    try {
      assertTrue(process.waitFor(15, TimeUnit.SECONDS));
      String log = Files.readString(output);
      assertEquals(2, process.exitValue());
      assertTrue(log.contains("RECOVERY_MYSQL_ROOT_PASSWORD"));
      assertFalse(log.contains("Spring Boot"));
      assertFalse(Files.exists(dir.resolve("work")));
    } finally {
      process.destroyForcibly();
    }
  }
}
