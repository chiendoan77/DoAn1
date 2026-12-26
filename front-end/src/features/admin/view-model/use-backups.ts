import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type {
  Backup,
  BackupBinlog,
  BackupStatus,
} from "@/features/admin/model/backup-types";
import { useToast } from "@/shared/ui/toast";
import { matchesAdminSearch } from "@/shared/lib/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import {
  type LogEntry,
  type DrillState,
  type CompareTable,
  listBackups,
  getBackupStatus,
  listBinlogs,
  getLatestDrill,
  getBackupLogs,
  startBackupJob,
  restoreBackup,
  startDrillJob,
  compareTables,
} from "../model/backups";

export type TabId = "overview" | "backups" | "drill" | "restore" | "compare";

export function useAdminBackupsViewModel() {
  const router = useRouter();
  const toast = useToast();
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
  const [confirmRestore, setConfirmRestore] = useState(false);
  const [restoreBackupId, setRestoreBackupId] = useState("");
  const [restoreTargetTime, setRestoreTargetTime] = useState("");
  const [schema, setSchema] = useState("doan1_identity");
  const [tables, setTables] = useState("");
  const [compareResult, setCompareResult] = useState<{
    tables: CompareTable[];
  } | null>(null);
  const [selectedTable, setSelectedTable] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/backups");
        return;
      }
      const [backupPage, statusValue, binlogPage, drillValue] =
        await Promise.all([
          listBackups(),
          getBackupStatus(),
          listBinlogs(),
          getLatestDrill(),
        ]);
      setBackups(backupPage.content);
      setStatus(statusValue);
      setBinlogs(binlogPage.content);
      setDrill(drillValue);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được trạng thái sao lưu.",
      );
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(load);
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

  async function createBackup() {
    setBusy(true);
    setError("");
    try {
      await startBackupJob();
      toast.success("Đã bắt đầu tạo Full Backup.");
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không thể tạo Full Backup.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function startRestore() {
    if (!selectedRestoreBackup || !restoreTimeValid) return;
    setBusy(true);
    setError("");
    try {
      await restoreBackup(selectedRestoreBackup, restoreTargetTime);
      setConfirmRestore(false);
      toast.success("Đã bắt đầu khôi phục PITR vào recovery instance.");
      await load();
    } catch (cause) {
      setConfirmRestore(false);
      setError(
        cause instanceof Error
          ? cause.message
          : "Không thể bắt đầu khôi phục PITR.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function startDrill() {
    setBusy(true);
    setError("");
    try {
      await startDrillJob();
      toast.success("Đã bắt đầu diễn tập restore.");
      setConfirmDrill(false);
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không thể bắt đầu diễn tập restore.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function runCompare() {
    setBusy(true);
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

  const selected =
    compareResult?.tables.find((table) => table.name === selectedTable) ?? null;
  const selectedRestoreBackup =
    backups.find((backup) => backup.backupId === restoreBackupId) ?? null;
  const latestBinlog = binlogs.reduce<BackupBinlog | null>((latest, item) => {
    if (
      !latest ||
      new Date(item.lastModified).getTime() >
        new Date(latest.lastModified).getTime()
    ) {
      return item;
    }
    return latest;
  }, null);
  const restoreTime = new Date(restoreTargetTime).getTime();
  const restoreTimeValid =
    Number.isFinite(restoreTime) &&
    Boolean(selectedRestoreBackup) &&
    Boolean(latestBinlog) &&
    restoreTime >= new Date(selectedRestoreBackup?.createdAt ?? "").getTime() &&
    restoreTime <= new Date(latestBinlog?.lastModified ?? "").getTime();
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
    busy,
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
    setConfirmDrill,
    confirmRestore,
    setConfirmRestore,
    restoreBackupId,
    setRestoreBackupId,
    restoreTargetTime,
    setRestoreTargetTime,
    schema,
    setSchema,
    tables,
    setTables,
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
    latestBinlog,
    restoreTimeValid,
    restoreBackupHasBinlog,
  };
}

export type AdminBackupsViewModel = ReturnType<typeof useAdminBackupsViewModel>;
