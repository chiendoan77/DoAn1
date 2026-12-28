export type Backup = {
  schemaVersion: number;
  backupId: string;
  createdAt: string;
  sha256: string;
  sizeBytes: number;
  databases: string[];
  binlogStartFile: string;
  binlogStartPosition: number;
};

export type BackupBinlog = {
  file: string;
  sizeBytes: number;
  lastModified: string;
};

type MissingSide = "PRIMARY" | "RECOVERY" | "BOTH";

export type CompareTable = {
  name: string;
  primaryRows: number | null;
  recoveryRows: number | null;
  checksumEqual: boolean | null;
  status:
    "SAME" | "DIFFERENT" | "SKIPPED" | "MISSING_TABLE" | "STRUCTURE_DIFFERENT";
  reason?: string;
  missingIn?: MissingSide;
  missingCount?: number;
  addedCount?: number;
  changedCount?: number;
  missingInPrimary: Array<{ key: string; row: Record<string, string | null> }>;
  addedInPrimary: Array<{ key: string }>;
  changed: Array<{ key: string; columns: string[] }>;
  truncated: boolean;
  skippedReason?: string;
};

export type CompareResult = {
  schema: string;
  comparedAt: string;
  complete: boolean;
  requestedTableCount: number | null;
  comparedTableCount: number;
  unprocessedTables: string[];
  missingIn: MissingSide | null;
  consistency: "FROZEN" | "OBSERVED_STABLE" | "SOURCE_CHANGED" | "UNVERIFIED";
  reason: string | null;
  tables: CompareTable[];
};

export type BackupStatus = {
  r2Warnings?: ("R2_IMAGE_BUCKET_CONFLICT" | "R2_RESTORE_KEY_NOT_SEPARATE")[];
  workerStartedAt?: string;
  stateAvailable?: boolean;
  scanConfirmed?: boolean;
  fullBackupAgeSeconds?: number | null;
  fullBackupOverdue?: boolean;
  lastSuccessfulDrillAt?: string;
  tempFreeBytes?: number | null;
  lastBackupErrorAt?: string;
  operationDurationMs?: number | null;
  updatedAt?: string;
  operationId?: string;
  operation?: string;
  operationStatus?: "RUNNING" | "SUCCEEDED" | "FAILED";
  operationPhase?: string;
  operationStartedAt?: string;
  operationCompletedAt?: string;
  operationError?: string | null;
  lastFullBackup?: Backup;
  lastFullBackupError?: string | null;
  lastBinlogArchiveError?: string | null;
  binlogHealth?: "GAP" | "ERROR" | "UNKNOWN" | "STALE" | "IDLE" | "PENDING";
  lastBinlogScanAttemptAt?: string;
  lastBinlogScanAt?: string;
  lastBinlogRotationAt?: string | null;
  lastBinlogUploadAt?: string;
  lastVerifiedCommitAt?: string | null;
  oldestUnarchivedCommitAt?: string | null;
  unarchivedAgeSeconds?: number | null;
  missingBinlogs?: string[];
  lastRestore?: {
    backupId: string;
    targetTime: string;
    recoveryHost: string;
    lastCommitUtc?: string;
    binlogFilesConsidered: string[];
  };
  lastRestoreError?: string | null;
};
