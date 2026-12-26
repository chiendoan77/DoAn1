import type {
  Backup,
  BackupBinlog,
  BackupStatus,
} from "@/features/admin/model/backup-types";
import type { PageResult } from "@/shared/model/api-types";
import { apiRequest } from "@/lib/api";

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
  drillId?: string;
  status: "RUNNING" | "PASS" | "FAIL" | "NONE";
  startedAt?: string | null;
  finishedAt?: string | null;
  durationMs?: number;
  backupFile?: string | null;
  steps?: DrillStep[];
  failureReason?: string;
};

export type CompareTable = {
  name: string;
  primaryRows: number;
  recoveryRows: number;
  checksumEqual: boolean;
  status: "SAME" | "DIFFERENT" | "SKIPPED";
  missingInPrimary: Array<{ key: string; row: Record<string, unknown> }>;
  addedInPrimary: Array<{ key: string }>;
  changed: Array<{ key: string; columns: string[] }>;
  truncated: boolean;
  skippedReason?: string;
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

export function getLatestDrill() {
  return apiRequest<DrillState>("admin/backups/drill/latest");
}

export function getBackupLogs(lastSeq: number) {
  return apiRequest<{
    entries: LogEntry[];
    lastSeq: number;
    bufferStartSeq: number;
  }>(`admin/backups/logs?after=${lastSeq}`);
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

export function startDrillJob() {
  return apiRequest<{ drillId: string; status: string }>(
    "admin/backups/drill",
    {
      method: "POST",
      body: JSON.stringify({ backupId: undefined }),
    },
  );
}

export function compareTables(schema: string, tables: string) {
  return apiRequest<{ tables: CompareTable[] }>("admin/backups/compare", {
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
