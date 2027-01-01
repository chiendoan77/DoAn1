import type {
  Backup,
  BackupBinlog,
  BackupStatus,
  CompareResult,
} from "@/features/admin/model/backup-types";
import type { PageResult } from "@/shared/model/api-types";
import { apiRequest } from "@/lib/client/api";

type LogLevel = "INFO" | "OK" | "WARN" | "FAIL";

export type LogEntry = {
  seq: number;
  timestamp: string;
  level: LogLevel;
  source: "BACKUP" | "BINLOG" | "DRILL" | "COMPARE" | "SYSTEM";
  message: string;
};

type DrillStep = {
  name: string;
  status: "OK" | "FAIL" | "WARN";
  detail: string;
};

export type DrillState = {
  drillId?: string | null;
  jobId?: string;
  status: "RUNNING" | "PASS" | "PARTIAL" | "FAIL" | "NONE";
  FULL_RESTORE?: "PASS" | "PARTIAL" | "FAIL";
  PITR_REPLAY?: "NOT_RUN" | "PASS" | "FAIL";
  imported?: boolean;
  verificationLevel?:
    | "NONE"
    | "IMPORTED"
    | "INVENTORY_ONLY"
    | "SNAPSHOT_CONTENT"
    | "LEGACY_UNVERIFIED";
  verifiedTables?: number;
  failedStep?: string;
  mismatch?: string;
  startedAt?: string | null;
  finishedAt?: string | null;
  durationMs?: number;
  backupFile?: string | null;
  steps?: DrillStep[];
  failureReason?: string;
};

export function listBackups() {
  return apiRequest<PageResult<Backup>>("admin/backups");
}

export function getBackupStatus() {
  return apiRequest<BackupStatus>("admin/backups/status");
}

export function listBinlogs() {
  return apiRequest<PageResult<BackupBinlog>>("admin/backups/binlogs");
}

export async function getLatestDrill(): Promise<DrillState> {
  const result = await apiRequest<DrillState>("admin/backups/drill/latest");
  if (
    result.status === "PASS" &&
    (result.FULL_RESTORE !== "PASS" ||
      result.verificationLevel !== "SNAPSHOT_CONTENT" ||
      !result.imported)
  ) {
    return {
      ...result,
      status: "PARTIAL",
      FULL_RESTORE: "PARTIAL",
      verificationLevel: "LEGACY_UNVERIFIED",
    };
  }
  return result;
}

export function getBackupLogs(lastSeq: number) {
  return apiRequest<{
    entries: LogEntry[];
    lastSeq: number;
    bufferStartSeq: number;
  }>(`admin/backups/logs?after=${lastSeq}`);
}

export function prepareBinlogs() {
  return apiRequest<{ jobId: string; status: "RUNNING" }>(
    "admin/backups/binlogs/prepare",
    {
      method: "POST",
      body: JSON.stringify({ confirmed: true }),
    },
  );
}

export function startBackupJob() {
  return apiRequest<{ jobId: string; status: string }>("admin/backups", {
    method: "POST",
  });
}

export function restoreBackup(
  selectedRestoreBackup: Backup,
  restoreTargetTime: string,
) {
  return apiRequest<{ jobId: string; status: string }>(
    "admin/backups/restore",
    {
      method: "POST",
      body: JSON.stringify({
        backupId: selectedRestoreBackup.backupId,
        targetTime: new Date(restoreTargetTime).toISOString(),
        target: "recovery",
        confirmed: true,
      }),
    },
  );
}

export function startDrillJob(backupId?: string) {
  return apiRequest<{ jobId: string; status: "RUNNING" }>(
    "admin/backups/drill",
    {
      method: "POST",
      body: JSON.stringify({
        backupId: backupId || undefined,
        confirmed: true,
      }),
    },
  );
}

export function compareTables(schema: string, tables: string) {
  return apiRequest<CompareResult>("admin/backups/compare", {
    method: "POST",
    body: JSON.stringify({
      schema,
      tables: tables
        ? tables
            .split(",")
            .map((item) => item.trim())
            .filter(Boolean)
        : [],
    }),
  });
}
