import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import type {
  Backup,
  BackupBinlog,
  BackupStatus,
  CompareResult,
} from "@/features/admin/model/backup-types";
import { mergeLogs } from "../model/backup-socket";
import { subscribeBackups } from "../model/admin-socket";
import { matchesAdminSearch } from "@/shared/lib/admin-search";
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
  const [logPaused, setLogPaused] = useState(false);
  const [logConnected, setLogConnected] = useState(false);
  const latestStatus = useRef<BackupStatus | null>(null);
  const activeJob = useRef<Job | null>(null);
  const loadId = useRef(0);
  const logRevision = useRef(0);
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

  const observe = useCallback((next: BackupStatus) => {
    const previous = latestStatus.current;
    latestStatus.current = next;
    setStatus(next);
    const job = activeJob.current;
    if (job) {
      const matching =
        next.operationId === job.id &&
        (!next.operation || next.operation === job.action);
      if (matching && next.operationStatus === "RUNNING") return false;
      if (
        !matching ||
        !["SUCCEEDED", "FAILED"].includes(next.operationStatus ?? "")
      ) {
        setUnconfirmed(
          `Chưa xác nhận được kết quả ${jobNames[job.action]} · ${job.id}. Kiểm tra nhật ký theo mã tác vụ.`,
        );
      }
      activeJob.current = null;
      setTracked(null);
      return true;
    }
    return (
      previous !== null &&
      (next.workerStartedAt !== previous.workerStartedAt ||
        next.lastFullBackup?.backupId !== previous.lastFullBackup?.backupId ||
        next.lastBinlogUploadAt !== previous.lastBinlogUploadAt ||
        (next.operationStatus !== "RUNNING" &&
          (previous.operationStatus === "RUNNING" ||
            previous.operationId !== next.operationId ||
            previous.operationStatus !== next.operationStatus)))
    );
  }, []);

  const load = useCallback(
    async (mode: "initial" | "manual" | "lists" = "initial") => {
      const id = ++loadId.current;
      const before = latestStatus.current;
      const revision = logRevision.current;
      setLoading(true);
      try {
        const account = await getCurrentAccount();
        if (id !== loadId.current) return;
        if (account.role !== "ADMIN") {
          setAuthorized(false);
          setIncomplete(false);
          router.replace("/login?next=/admin/backups");
          return;
        }
        setAuthorized(true);
        const [backupPage, statusValue, binlogPage, drillValue, logPage] =
          await Promise.allSettled([
            listBackups(),
            mode === "lists" ? undefined : getBackupStatus(),
            listBinlogs(),
            getLatestDrill(),
            mode === "manual" ? getBackupLogs(0) : undefined,
          ]);
        if (id !== loadId.current) return;
        // Never replace a newer socket update with an older HTTP response.
        if (
          statusValue.status === "fulfilled" &&
          statusValue.value &&
          before === latestStatus.current
        ) {
          observe(statusValue.value);
        }
        if (
          logPage.status === "fulfilled" &&
          logPage.value &&
          revision === logRevision.current
        ) {
          setLogs(mergeLogs([], logPage.value.entries));
        }
        if (backupPage.status === "fulfilled")
          setBackups(backupPage.value.content);
        if (binlogPage.status === "fulfilled")
          setBinlogs(binlogPage.value.content);
        if (drillValue.status === "fulfilled") setDrill(drillValue.value);
        setIncomplete(
          [backupPage, statusValue, binlogPage, drillValue, logPage].some(
            (part) => part.status === "rejected",
          ),
        );
      } catch {
        if (id === loadId.current) setIncomplete(true);
      } finally {
        if (id === loadId.current) setLoading(false);
      }
    },
    [router, observe],
  );

  useEffect(() => {
    let cancelled = false;
    void Promise.resolve().then(() => {
      if (!cancelled) void load();
    });
    return () => {
      cancelled = true;
    };
  }, [load]);

  useEffect(() => {
    if (!authorized) return;
    return subscribeBackups({
      connection: setLogConnected,
      logs(update) {
        logRevision.current++;
        setLogs(update);
      },
      status(next) {
        if (observe(next)) void load("lists");
      },
    });
  }, [authorized, load, observe]);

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
    const before = latestStatus.current;
    try {
      const job = await send();
      if (!job?.jobId || job.status !== "RUNNING")
        throw new Error(
          "Chưa nhận được mã tác vụ. Hãy kiểm tra trạng thái trước khi thử lại.",
        );
      activeJob.current = { id: job.jobId, action };
      setTracked(activeJob.current);
      if (action === "prepare_binlogs") setRestoreTargetTime("");
      // A fast worker may already have finished before the 202 reaches the browser.
      const latest = latestStatus.current;
      if (latest !== before && latest?.operationId === job.jobId) {
        if (observe(latest)) return;
      }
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

  async function runCompare() {
    setBusy(true);
    setCompareResult(null);
    setSelectedTable("");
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
    refresh: () => load("manual"),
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
      setCompareResult(null);
    },
    tables,
    setTables: (value: string) => {
      setTables(value);
      setCompareResult(null);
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
