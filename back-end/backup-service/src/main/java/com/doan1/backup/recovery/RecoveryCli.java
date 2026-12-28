package com.doan1.backup.recovery;

import com.doan1.backup.service.BinlogReplayPlan;
import com.doan1.backup.service.R2Storage;
import com.doan1.backup.service.RecoveryAudit;
import com.doan1.backup.service.RecoveryExecutor;
import com.doan1.backup.service.RecoveryPlanner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

/** Single-use recovery commands. Never bootstrap Spring or the scheduled worker here. */
public final class RecoveryCli {
  private RecoveryCli() {}

  private static final class UsageError extends IllegalArgumentException {
    UsageError(String detail) {
      super(detail);
    }
  }

  @FunctionalInterface
  interface MysqlRunner {
    String execute(ProcessBuilder command) throws IOException, InterruptedException;
  }

  public static int run(String[] args) {
    // The standalone SDK can print startup diagnostics to stdout. Reserve it for the result.
    PrintStream output = System.out;
    try {
      System.setOut(System.err);
      return run(args, System.getenv(), RecoveryTargetGuard::execute, output);
    } finally {
      System.setOut(output);
    }
  }

  static int run(String[] args, Map<String, String> env, MysqlRunner mysql) {
    return run(args, env, mysql, System.out);
  }

  private static int run(
      String[] args, Map<String, String> env, MysqlRunner mysql, PrintStream output) {
    try {
      if (Arrays.equals(args, new String[] {"recovery", "list"})) {
        checkReadSettings(env);
        output.println(new ObjectMapper().writeValueAsString(planner(env).list()));
        return 0;
      }
      boolean check = Arrays.equals(args, new String[] {"recovery", "check"});
      boolean pitr = args.length >= 3 && "PITR".equals(args[2]);
      int options = pitr ? 6 : 4;
      boolean restore =
          args.length == options + 4
              && "restore".equals(args[1])
              && "--confirm-plan".equals(args[options])
              && args[options + 1].matches("[0-9a-f]{64}")
              && "--confirm-target".equals(args[options + 2]);
      if (!check
          && (!(restore || (args.length == options && "plan".equals(args[1])))
              || !"recovery".equals(args[0])
              || !(pitr ? "--target".equals(args[4]) : "FULL_ONLY".equals(args[2]))
              || !args[3].matches("doan1-full-[0-9]{8}T[0-9]{6}Z"))) {
        throw new UsageError(
            "Expected recovery check, list, plan or restore FULL_ONLY|PITR <id> [--target <cutoff>] with explicit restore confirmations.");
      }
      if (pitr) {
        if (!"true".equals(env.get("RECOVERY_PITR_ENABLED")))
          throw new UsageError("PITR requires a fresh PITR project.");
        try {
          BinlogReplayPlan.validateTarget(args[5]);
        } catch (IllegalArgumentException invalid) {
          throw new UsageError("Expected ISO 8601 with offset or doan1-bin.NNNNNN:position.");
        }
      }
      boolean importer = !check || env.containsKey("RECOVERY_MYSQL_IMPORT_PASSWORD");
      String password =
          required(
              env, importer ? "RECOVERY_MYSQL_IMPORT_PASSWORD" : "RECOVERY_MYSQL_ROOT_PASSWORD");
      String project = required(env, "RECOVERY_PROJECT");
      String expected = required(env, "RECOVERY_EXPECTED_UUID");
      if (!project.matches("doan1-dr-[a-z0-9][a-z0-9-]{0,38}")
          || !RecoveryTargetGuard.HOST.equals(
              env.getOrDefault("RECOVERY_MYSQL_HOST", RecoveryTargetGuard.HOST))
          || !"3306".equals(env.getOrDefault("RECOVERY_MYSQL_PORT", "3306"))) {
        throw new UsageError("Invalid recovery project or target.");
      }
      if (!validUuid(expected) || (restore && !expected.equals(args[options + 3]))) {
        throw new UsageError("Invalid RECOVERY_EXPECTED_UUID.");
      }
      checkReadSettings(env);
      String user = importer ? RecoveryTargetGuard.IMPORT_USER : "root";
      boolean replayAccess = pitr || (check && "true".equals(env.get("RECOVERY_PITR_ENABLED")));
      String result = mysql.execute(RecoveryTargetGuard.probe(password, user, replayAccess));
      RecoveryTargetGuard.verify(project, expected, result, user, replayAccess);
      if (!check) {
        return recover(
            args, env, project, expected, password, restore, pitr ? args[5] : null, output);
      }
      output.println(
          "RECOVERY_CHECK_OK project=" + project + " uuid=" + expected + " r2=configuration-only");
      return 0;
    } catch (IllegalArgumentException invalid) {
      System.err.println(
          "RECOVERY_CONFIG_ERROR "
              + (invalid instanceof UsageError
                  ? invalid.getMessage()
                  : "Invalid recovery settings."));
      return 2;
    } catch (IllegalStateException rejected) {
      System.err.println("RECOVERY_TARGET_REJECTED " + rejection(rejected.getMessage()));
    } catch (IOException unavailable) {
      System.err.println("RECOVERY_FAILED Check connectivity, credentials and temporary space.");
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      System.err.println("RECOVERY_FAILED Interrupted.");
    } catch (software.amazon.awssdk.core.exception.SdkException unavailable) {
      System.err.println("RECOVERY_FAILED Cannot read R2 objects.");
    } catch (RuntimeException failed) {
      System.err.println("RECOVERY_FAILED Unable to complete recovery.");
    }
    return 1;
  }

  // Only fixed diagnostics and validated recovery coordinates may reach stderr.
  private static String rejection(String message) {
    if (message == null) return "Recovery rejected.";
    String file = "doan1-bin\\.[0-9]{6}";
    String position = file + ":[0-9]+";
    String verified = "(snapshot|" + position + "@[0-9TZ.:+-]+)";
    if (message.matches(
            "AMBIGUOUS_SECOND\\. Choose a verified position: " + position + " or " + position)
        || message.matches(
            "(MISSING_START|BINLOG_GAP_OR_UNPROVEN_TARGET) "
                + file
                + " lastVerified="
                + verified
                + "; choose an earlier position or FULL_ONLY\\.")
        || message.matches("(UNPROVEN_BINLOG_TAIL|UNPROVEN_STOP_BOUNDARY) lastVerified=" + verified)
        || message.matches(
            "(MISSING_BINLOG_SHA256|BINLOG_SIZE_MISMATCH|BINLOG_SHA256_MISMATCH) " + file))
      return message;
    return switch (message) {
      case "Unexpected MySQL response.",
          "Recovery lock unavailable.",
          "Server UUID, hostname or account mismatch.",
          "Cannot verify schema visibility.",
          "Recovery instance is not empty.",
          "Missing PITR privileges.",
          "Previous import attempt. Use a fresh project.",
          "TARGET_BEFORE_FIRST_COMMIT. Choose FULL_ONLY.",
          "SHA256 full backup không khớp.",
          "SOURCE_HISTORY_UNCERTAIN",
          "INVALID_BACKUP_START",
          "TARGET_BEFORE_DUMP",
          "TARGET_BEFORE_OR_AT_DUMP",
          "MISSING_START_COORDINATES",
          "INVALID_OR_UNSUPPORTED_BINLOG",
          "DUMP_COORDINATE_MISMATCH",
          "BINLOG_DECODE_FAILED",
          "UNSUPPORTED_EVENT_OR_SCHEMA_SCOPE",
          "INVALID_TRANSACTION_BOUNDARY",
          "OBJECT_CHANGED",
          "INVALID",
          "UNSUPPORTED_VERSION",
          "LEGACY_INCOMPLETE",
          "ARCHIVE_SIZE_MISMATCH",
          "INSUFFICIENT_TEMP_SPACE",
          "INVALID_GZIP_OR_INSUFFICIENT_SPACE",
          "UNEXPECTED_SCHEMA",
          "INVALID_TABLE_INVENTORY",
          "INCOMPLETE_DUMP",
          "PLAN_OR_TARGET_CHANGED",
          "INCOMPLETE_IMPORT",
          "INVALID_DATA_OR_FLYWAY_HISTORY",
          "UNEXPECTED_IMPORT_OUTPUT",
          "IMPORT_OR_VERIFICATION_FAILED",
          "LOCK_OR_TARGET_CHANGED" ->
          message;
      default -> "Recovery rejected.";
    };
  }

  private static RecoveryPlanner planner(Map<String, String> env) {
    R2Storage r2 =
        R2Storage.recoveryReader(
            env.getOrDefault("R2_ACCOUNT_ID", ""),
            env.getOrDefault("R2_ENDPOINT", ""),
            env.get("R2_BUCKET"),
            env.getOrDefault("R2_REGION", "auto"),
            env.get("R2_RESTORE_ACCESS_KEY_ID"),
            env.get("R2_RESTORE_SECRET_ACCESS_KEY"));
    return new RecoveryPlanner(r2, Path.of(System.getProperty("java.io.tmpdir")));
  }

  private static int recover(
      String[] args,
      Map<String, String> env,
      String project,
      String uuid,
      String password,
      boolean restore,
      String target,
      PrintStream output)
      throws IOException, InterruptedException {
    Path marker =
        Path.of(
            "/var/lib/backup-worker",
            "attempt-" + uuid.toLowerCase(java.util.Locale.ROOT) + ".log");
    if (Files.exists(marker))
      throw new IllegalStateException("Previous import attempt. Use a fresh project.");
    ObjectMapper mapper = new ObjectMapper();
    try (var prepared = planner(env).prepare(args[3], project, uuid, target)) {
      if (!restore) {
        output.println(mapper.writeValueAsString(prepared.plan()));
        return 0;
      }
      var audit = new RecoveryAudit(marker);
      try {
        var counts =
            RecoveryExecutor.restore(
                prepared,
                args[args.length - 3],
                args[args.length - 1],
                (file, plan) -> RecoveryTargetGuard.restore(password, file, plan, audit));
        output.println(
            mapper.writeValueAsString(
                Map.of(
                    "status",
                    "STRUCTURE_VERIFIED",
                    "appliedThrough",
                    prepared.plan().replay() == null
                        ? "SNAPSHOT"
                        : prepared.plan().replay().stopFile()
                            + ":"
                            + prepared.plan().replay().stopPosition(),
                    "plan",
                    prepared.plan(),
                    "rowCounts",
                    counts,
                    "flyway",
                    "NONEMPTY_NO_FAILED_MIGRATIONS")));
        return 0;
      } catch (IOException | RuntimeException | InterruptedException failed) {
        if (audit.incomplete())
          System.err.println(
              "RECOVERY_INCOMPLETE Preserve target and audit volume. Retry on a fresh project.");
        throw failed;
      }
    }
  }

  private static boolean validUuid(String value) {
    try {
      return UUID.fromString(value).toString().equalsIgnoreCase(value);
    } catch (IllegalArgumentException invalid) {
      return false;
    }
  }

  private static void checkReadSettings(Map<String, String> env) {
    if (!env.getOrDefault("R2_ACCESS_KEY_ID", "").isBlank()
        || !env.getOrDefault("R2_SECRET_ACCESS_KEY", "").isBlank()) {
      throw new UsageError("Remove writer credentials from the recovery environment.");
    }
    required(env, "R2_RESTORE_ACCESS_KEY_ID");
    required(env, "R2_RESTORE_SECRET_ACCESS_KEY");
    required(env, "R2_BUCKET");
    String endpoint = env.getOrDefault("R2_ENDPOINT", "");
    if (endpoint.isBlank()) {
      if (!required(env, "R2_ACCOUNT_ID").matches("[a-zA-Z0-9-]+")) {
        throw new UsageError("Invalid R2_ACCOUNT_ID.");
      }
      return;
    }
    try {
      R2Storage.checkedEndpoint(endpoint);
    } catch (IllegalArgumentException invalid) {
      throw new UsageError("Invalid R2_ENDPOINT. Use HTTPS.");
    }
  }

  private static String required(Map<String, String> env, String name) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      throw new UsageError("Missing " + name);
    }
    return value;
  }
}
