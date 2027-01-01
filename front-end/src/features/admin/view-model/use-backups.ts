import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type {
  Backup,
  BackupBinlog,
  BackupStatus,
  CompareResult,
} from "@/features/admin/model/backup-types";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import {
  type LogEntry,
  type DrillState,
  listBackups,
  getBackupStatus,
  listBinlogs,
  getLatestDrill,
  getBackupLogs,
  startBackupJob,
  prepareBinlogs,
  restoreBackup,
  startDrillJob,
  compareTables,
} from "../model/backups";

export type TabId = "overview" | "backups" | "drill" | "restore" | "compare";

const jobNames = {
  full_backup: "Full Backup",
  prepare_binlogs: "Chuẩn bị binlog",
  restore_recovery: "Khôi phục PITR",
  drill_restore: "Diễn tập Restore",
};
type Job = { id: string; action: keyof typeof jobNames };

function replacesRecovery(action?: string) {
  return action === "drill_restore" || action === "restore_recovery";
}

export function useAdminBackupsViewModel() {
  const router = useRouter();
  const [tab, setTab] = useState<TabId>("overview");
  const [backups, setBackups] = useState<Backup[]>([]);
  const [binlogs, setBinlogs] = useState<BackupBinlog[]>([]);
  const [status, setStatus] = useState<BackupStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [logs, setLogs] = useState<LogEntry[]>([]);
  const [lastSeq, setLastSeq] = useState(0);
  const [logPaused, setLogPaused] = useState(false);
  const [logConnected, setLogConnected] = useState(true);
  const [drill, setDrill] = useState<DrillState>({ status: "NONE" });
  const [confirmDrill, setConfirmDrill] = useState(false);
  const [drillBackupId, setDrillBackupId] = useState("");
  const [confirmRestore, setConfirmRestore] = useState(false);
  const [confirmPrepare, setConfirmPrepare] = useState(false);
  const [tracked, setTracked] = useState<Job | null>(null);
  const [unconfirmed, setUnconfirmed] = useState("");
  const [authorized, setAuthorized] = useState(false);
  const [incomplete, setIncomplete] = useState(false);
  const [restoreBackupId, setRestoreBackupId] = useState("");
  const [restoreTargetTime, setRestoreTargetTime] = useState("");
  const [schema, setSchema] = useState("doan1_identity");
  const [tables, setTables] = useState("");
  const [compareResult, setCompareResult] = useState<CompareResult | null>(
    null,
  );
  const [selectedTable, setSelectedTable] = useState("");

  const clearComparison = useCallback(() => {
    setCompareResult(null);
    setSelectedTable("");
  }, []);

  const load = useCallback(
    async (latest?: BackupStatus) => {
      setLoading(true);
      if (latest) setStatus(latest);
      try {
        const account = await getCurrentAccount();
        if (account.role !== "ADMIN") {
          setAuthorized(false);
          setIncomplete(false);
          router.replace("/login?next=/admin/backups");
          return;
        }
        setAuthorized(true);
        const [backupPage, statusValue, binlogPage, drillValue] =
          await Promise.allSettled([
            listBackups(),
            latest ? Promise.resolve(latest) : getBackupStatus(),
            listBinlogs(),
            getLatestDrill(),
          ]);
        setStatus(
          statusValue.status === "fulfilled" ? statusValue.value : null,
        );
        setBackups(
          backupPage.status === "fulfilled" ? backupPage.value.content : [],
        );
        setBinlogs(
          binlogPage.status === "fulfilled" ? binlogPage.value.content : [],
        );
        setDrill(
          drillValue.status === "fulfilled"
            ? drillValue.value
            : { status: "NONE" },
        );
        setIncomplete(
          [backupPage, statusValue, binlogPage, drillValue].some(
            (part) => part.status === "rejected",
          ),
        );
      } catch {
        setStatus(null);
        setIncomplete(true);
      } finally {
        setLoading(false);
      }
    },
    [router],
  );

  useEffect(() => {
    void Promise.resolve().then(() => load());
  }, [load]);

  const pollLogs = useCallback(async () => {
    if (document.visibilityState === "hidden") return;
    try {
      const response = await getBackupLogs(lastSeq);
      if (response.bufferStartSeq > lastSeq && lastSeq !== 0) {
        setLogs([]);
        setLastSeq(0);
        return;
      }
      setLogs((current) => {
        const bySeq = new Map(current.map((entry) => [entry.seq, entry]));
        response.entries.forEach((entry) => bySeq.set(entry.seq, entry));
        const next = [...bySeq.values()].sort(
          (first, second) => first.seq - second.seq,
        );
        return next.slice(-500);
      });
      setLastSeq(response.lastSeq);
      setLogConnected(true);
    } catch {
      setLogConnected(false);
    }
  }, [lastSeq]);

  useEffect(() => {
    void Promise.resolve().then(pollLogs);
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible") void pollLogs();
    }, 5000);
    return () => window.clearInterval(timer);
  }, [pollLogs]);

  const recentWarnings = logs
    .filter((entry) => entry.level === "FAIL" || entry.level === "WARN")
    .slice(-5);
  const filteredBackups = backups.filter((backup) =>
    matchesAdminSearch(
      search,
      backup.backupId,
      backup.createdAt,
      backup.sizeBytes,
      backup.sha256,
    ),
  );

  async function submit(
    action: Job["action"],
    send: () => Promise<{ jobId: string; status: string }>,
  ) {
    setBusy(true);
    setError("");
    setUnconfirmed("");
    try {
      const job = await send();
      if (!job?.jobId || job.status !== "RUNNING")
        throw new Error(
          "Chưa nhận được mã tác vụ. Hãy kiểm tra trạng thái trước khi thử lại.",
        );
      setTracked({ id: job.jobId, action });
      // A failed import can also leave recovery partially replaced.
      if (replacesRecovery(action)) clearComparison();
      if (action === "prepare_binlogs") setRestoreTargetTime("");
      if (action === "drill_restore")
        setDrill({ jobId: job.jobId, status: "RUNNING" });
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không xác nhận được yêu cầu. Hãy kiểm tra trạng thái trước khi thử lại.",
      );
    } finally {
      setConfirmRestore(false);
      setConfirmPrepare(false);
      setConfirmDrill(false);
      setBusy(false);
    }
  }

  const createBackup = () => submit("full_backup", startBackupJob);
  const startPrepare = () => submit("prepare_binlogs", prepareBinlogs);
  const startDrill = () =>
    submit("drill_restore", () => startDrillJob(drillBackupId));
  function startRestore() {
    if (!selectedRestoreBackup || !restoreTimeValid || !restoreBackupHasBinlog)
      return;
    return submit("restore_recovery", () =>
      restoreBackup(selectedRestoreBackup, restoreTargetTime),
    );
  }

  // Follow the accepted job across tabs. Transport errors do not complete it.
  const observedId = status?.operationId;
  const observedRunning = status?.operationStatus === "RUNNING";
  const startedAt = status?.workerStartedAt;
  const fullId = status?.lastFullBackup?.backupId;
  const uploadedAt = status?.lastBinlogUploadAt;
  const lastDrillAt = status?.lastSuccessfulDrillAt;
  const restoredBackup = status?.lastRestore?.backupId;
  const restoredTime = status?.lastRestore?.targetTime;
  const disconnected = status === null;
  useEffect(() => {
    if (loading || busy) return;
    if (!authorized) {
      if (!incomplete) return;
      const retry = setTimeout(() => void load(), 2000);
      return () => clearTimeout(retry);
    }
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    async function refresh() {
      try {
        const next = await getBackupStatus();
        if (stopped) return;
        if (!next) throw new Error();
        // Another admin may have restored between polls, even before a later job.
        if (
          (next.operationId !== observedId && replacesRecovery(next.operation)) ||
          next.workerStartedAt !== startedAt ||
          next.lastSuccessfulDrillAt !== lastDrillAt ||
          next.lastRestore?.backupId !== restoredBackup ||
          next.lastRestore?.targetTime !== restoredTime
        ) {
          clearComparison();
        }
        const changed =
          next.operationId !== observedId ||
          next.workerStartedAt !== startedAt ||
          next.lastFullBackup?.backupId !== fullId ||
          next.lastBinlogUploadAt !== uploadedAt;
        if (
          tracked &&
          (next.operationId !== tracked.id ||
            next.operationStatus !== "RUNNING")
        ) {
          const matching =
            next.operationId === tracked.id &&
            (!next.operation || next.operation === tracked.action);
          if (
            !matching ||
            !["SUCCEEDED", "FAILED"].includes(next.operationStatus ?? "")
          ) {
            setUnconfirmed(
              `Chưa xác nhận được kết quả ${jobNames[tracked.action]} · ${tracked.id}. Kiểm tra nhật ký theo mã tác vụ.`,
            );
          }
          setTracked(null);
          void load(next);
          return;
        }
        if (
          !tracked &&
          (incomplete ||
            disconnected ||
            changed ||
            (observedRunning && next.operationStatus !== "RUNNING"))
        ) {
          void load(next);
          return;
        }
        setStatus(next);
        timer = setTimeout(
          refresh,
          tracked || next.operationStatus === "RUNNING" ? 2000 : 15000,
        );
      } catch {
        if (stopped) return;
        setStatus(null);
        timer = setTimeout(refresh, 2000);
      }
    }
    timer = setTimeout(
      refresh,
      tracked ? 500 : observedRunning || disconnected ? 2000 : 15000,
    );
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [
    authorized,
    busy,
    loading,
    tracked,
    observedId,
    observedRunning,
    startedAt,
    fullId,
    uploadedAt,
    lastDrillAt,
    restoredBackup,
    restoredTime,
    clearComparison,
    disconnected,
    incomplete,
    load,
  ]);

  async function runCompare() {
    setBusy(true);
    clearComparison();
    setError("");
    try {
      const result = await compareTables(schema, tables);
      setCompareResult(result);
      setSelectedTable(result.tables[0]?.name ?? "");
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không thể so sánh dữ liệu.",
      );
    } finally {
      setBusy(false);
    }
  }

  const operationName = tracked
    ? jobNames[tracked.action]
    : (jobNames[status?.operation as keyof typeof jobNames] ?? "Tác vụ");
  const operationMessage =
    tracked && tracked.id !== status?.operationId
      ? `Đã tiếp nhận ${operationName} · ${tracked.id}. Đang chờ kết quả.`
      : !status?.operationId
        ? ""
        : status.operationStatus === "RUNNING"
          ? `${operationName} đang xử lý · ${status.operationId}`
          : status.operationStatus === "SUCCEEDED"
            ? `${operationName} đã hoàn tất · ${status.operationId}`
            : status.operationStatus === "FAILED"
              ? `${operationName} thất bại · ${status.operationId}`
              : "";

  const selected =
    compareResult?.tables.find((table) => table.name === selectedTable) ?? null;
  const selectedRestoreBackup =
    backups.find((backup) => backup.backupId === restoreBackupId) ?? null;
  // A later verified transaction is required to prove the end of a target second.
  const lastCommit = new Date(status?.lastVerifiedCommitAt ?? "").getTime();
  const lastTargetSecond = Math.floor(lastCommit / 1000) * 1000 - 1000;
  const createdAt = Date.parse(selectedRestoreBackup?.createdAt ?? "");
  const restoreLimit =
    lastTargetSecond >= createdAt &&
    status?.scanConfirmed !== false &&
    status?.stateAvailable !== false &&
    !status?.missingBinlogs?.length &&
    !status?.lastBinlogArchiveError &&
    (status?.binlogHealth === "IDLE" || status?.binlogHealth === "PENDING")
      ? new Date(lastTargetSecond).toISOString()
      : undefined;
  const restoreTime = new Date(restoreTargetTime).getTime();
  const restoreTimeValid =
    !loading &&
    !tracked &&
    !incomplete &&
    status?.operationStatus !== "RUNNING" &&
    Number.isFinite(restoreTime) &&
    Boolean(selectedRestoreBackup) &&
    restoreTime >= createdAt &&
    restoreTime <= new Date(restoreLimit ?? "").getTime();
  const restoreBackupHasBinlog = Boolean(
    selectedRestoreBackup &&
    binlogs.some((item) => item.file === selectedRestoreBackup.binlogStartFile),
  );

  return {
    tab,
    setTab,
    backups,
    binlogs,
    status,
    loading,
    busy: busy || Boolean(tracked) || status?.operationStatus === "RUNNING",
    tracked,
    incomplete,
    unconfirmed,
    operationMessage,
    error,
    search,
    setSearch,
    logs,
    setLogs,
    logPaused,
    setLogPaused,
    logConnected,
    drill,
    confirmDrill,
    drillBackupId,
    setDrillBackupId,
    setConfirmDrill,
    confirmRestore,
    confirmPrepare,
    setConfirmPrepare,
    startPrepare,
    preparing: tracked?.action === "prepare_binlogs",
    setConfirmRestore,
    restoreBackupId,
    setRestoreBackupId,
    restoreTargetTime,
    setRestoreTargetTime,
    schema,
    setSchema: (value: string) => {
      setSchema(value);
      clearComparison();
    },
    tables,
    setTables: (value: string) => {
      setTables(value);
      clearComparison();
    },
    compareResult,
    selectedTable,
    setSelectedTable,
    recentWarnings,
    filteredBackups,
    createBackup,
    startRestore,
    startDrill,
    runCompare,
    selected,
    selectedRestoreBackup,
    restoreLimit,
    restoreTimeValid,
    restoreBackupHasBinlog,
  };
}

export type AdminBackupsViewModel = ReturnType<typeof useAdminBackupsViewModel>;
