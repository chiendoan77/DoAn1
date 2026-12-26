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

export type BackupStatus = {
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
  missingBinlogs?: string[];
  lastRestore?: {
    backupId: string;
    targetTime: string;
    recoveryHost: string;
    binlogFilesConsidered: string[];
  };
  lastRestoreError?: string | null;
};
