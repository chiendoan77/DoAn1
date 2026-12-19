"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Account,
  Backup,
  BackupBinlog,
  BackupStatus,
  PageResult,
  apiRequest,
} from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useToast } from "@/shared/ui/toast";
import { AdminSearch, matchesAdminSearch } from "./admin-search";
import { PageHeader } from "@/shared/ui/page-header";
import { Tabs } from "@/shared/ui/tabs";
import { formatDateTime } from "@/shared/lib/format";
import styles from "./backups-page.module.css";

type TabId = "overview" | "backups" | "drill" | "restore" | "compare";
type LogLevel = "INFO" | "OK" | "WARN" | "FAIL";
type LogEntry = {
  seq: number;
  timestamp: string;
  level: LogLevel;
  source: "BACKUP" | "BINLOG" | "DRILL" | "COMPARE" | "SYSTEM";
  message: string;
};
type DrillStep = { name: string; status: "OK" | "FAIL" | "WARN"; detail: string };
type DrillState = {
  drillId?: string;
  status: "RUNNING" | "PASS" | "FAIL" | "NONE";
  startedAt?: string | null;
  finishedAt?: string | null;
  durationMs?: number;
  backupFile?: string | null;
  steps?: DrillStep[];
  failureReason?: string;
};
type CompareTable = {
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

function dateTimeLocalValue(value?: string) {
  if (!value) return "";
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return "";
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 19);
}

function formatRestoreTime(value: string | Date) {
  const date = typeof value === "string" ? new Date(value) : value;
  return new Intl.DateTimeFormat("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hour12: false,
    timeZoneName: "short",
  }).format(date);
}

export function AdminBackupsPage() {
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
  const [compareResult, setCompareResult] = useState<{ tables: CompareTable[] } | null>(null);
  const [selectedTable, setSelectedTable] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/backups");
        return;
      }
      const [backupPage, statusValue, binlogPage, drillValue] = await Promise.all([
        apiRequest<PageResult<Backup>>("admin/backups"),
        apiRequest<BackupStatus>("admin/backups/status"),
        apiRequest<PageResult<BackupBinlog>>("admin/backups/binlogs"),
        apiRequest<DrillState>("admin/backups/drill/latest"),
      ]);
      setBackups(backupPage.content);
      setStatus(statusValue);
      setBinlogs(binlogPage.content);
      setDrill(drillValue);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được trạng thái sao lưu.");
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
      const response = await apiRequest<{
        entries: LogEntry[];
        lastSeq: number;
        bufferStartSeq: number;
      }>(`admin/backups/logs?after=${lastSeq}`);
      if (response.bufferStartSeq > lastSeq && lastSeq !== 0) {
        setLogs([]);
        setLastSeq(0);
        return;
      }
      setLogs((current) => {
        const bySeq = new Map(current.map((entry) => [entry.seq, entry]));
        response.entries.forEach((entry) => bySeq.set(entry.seq, entry));
        const next = [...bySeq.values()].sort((first, second) => first.seq - second.seq);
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

  const filteredBackups = backups.filter((backup) =>
    matchesAdminSearch(search, backup.backupId, backup.createdAt, backup.sizeBytes, backup.sha256),
  );

  async function createBackup() {
    setBusy(true);
    setError("");
    try {
      await apiRequest<{ jobId: string; status: string }>("admin/backups", { method: "POST" });
      toast.success("Đã bắt đầu tạo Full Backup.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể tạo Full Backup.");
    } finally {
      setBusy(false);
    }
  }

  async function startRestore() {
    if (!selectedRestoreBackup || !restoreTimeValid) return;
    setBusy(true);
    setError("");
    try {
      await apiRequest<{ jobId: string; status: string }>("admin/backups/restore", {
        method: "POST",
        body: JSON.stringify({
          backupId: selectedRestoreBackup.backupId,
          targetTime: new Date(restoreTargetTime).toISOString(),
          target: "recovery",
          confirmed: true,
        }),
      });
      setConfirmRestore(false);
      toast.success("Đã bắt đầu khôi phục PITR vào recovery instance.");
      await load();
    } catch (cause) {
      setConfirmRestore(false);
      setError(cause instanceof Error ? cause.message : "Không thể bắt đầu khôi phục PITR.");
    } finally {
      setBusy(false);
    }
  }

  async function startDrill() {
    setBusy(true);
    setError("");
    try {
      await apiRequest<{ drillId: string; status: string }>("admin/backups/drill", {
        method: "POST",
        body: JSON.stringify({ backupId: undefined }),
      });
      toast.success("Đã bắt đầu diễn tập restore.");
      setConfirmDrill(false);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể bắt đầu diễn tập restore.");
    } finally {
      setBusy(false);
    }
  }

  async function runCompare() {
    setBusy(true);
    setError("");
    try {
      const result = await apiRequest<{ tables: CompareTable[] }>("admin/backups/compare", {
        method: "POST",
        body: JSON.stringify({
          schema,
          tables: tables ? tables.split(",").map((item) => item.trim()).filter(Boolean) : [],
        }),
      });
      setCompareResult(result);
      setSelectedTable(result.tables[0]?.name ?? "");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể so sánh dữ liệu.");
    } finally {
      setBusy(false);
    }
  }

  const selected =
    compareResult?.tables.find((table) => table.name === selectedTable) ?? null;
  const selectedRestoreBackup =
    backups.find((backup) => backup.backupId === restoreBackupId) ?? null;
  const latestBinlog = binlogs.reduce<BackupBinlog | null>((latest, item) => {
    if (!latest || new Date(item.lastModified).getTime() > new Date(latest.lastModified).getTime()) {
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

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className={styles.adminBackupsLayout}>
        <div className={styles.adminBackupsContent}>
          <PageHeader
            title="Sao lưu và khôi phục dữ liệu"
            description="Quản trị Full Backup, diễn tập restore và so sánh dữ liệu."
            action={
              tab === "backups" ? (
                <button type="button" disabled={busy || loading} onClick={() => void createBackup()} className={styles.primaryAction}>
                  Chạy backup ngay
                </button>
              ) : null
            }
          />

          {error && <p role="alert" className={styles.errorMessage}>{error}</p>}

          <div className={styles.tabList}>
            <Tabs
              label="Chức năng sao lưu"
              value={tab}
              onChange={(value) => setTab(value as TabId)}
              tabs={[
                { id: "overview", label: "Tổng quan" },
                { id: "backups", label: "Bản sao lưu" },
                { id: "drill", label: "Diễn tập" },
                { id: "restore", label: "Khôi phục PITR" },
                { id: "compare", label: "So sánh dữ liệu" },
              ]}
            />
          </div>

          {tab === "overview" && (
            <div className={styles.tabPanel} role="tabpanel">
              <div className={styles.summaryGrid}>
                <article className={styles.summaryCard}><h2>Full backup gần nhất</h2><p>{status?.lastFullBackup?.createdAt ? formatDateTime(status.lastFullBackup.createdAt) : "Chưa có"}</p></article>
                <article className={styles.summaryCard}><h2>Binlog đã archive</h2><p>{binlogs.length} file</p></article>
                <article className={styles.summaryCard}><h2>Lần diễn tập gần nhất</h2><p>{drill.status === "NONE" ? "Chưa có" : `${drill.status} · ${drill.finishedAt ? formatDateTime(drill.finishedAt) : ""}`}</p></article>
                <article className={styles.summaryCard}><h2>Trạng thái dịch vụ</h2><p>{status?.operationStatus === "RUNNING" ? "Đang xử lý" : "Sẵn sàng"}</p></article>
              </div>
              <section className={styles.warningCard}>
                <h2>Cảnh báo cần chú ý</h2>
                {logs.filter((entry) => entry.level === "FAIL" || entry.level === "WARN").slice(-5).length ? (
                  logs.filter((entry) => entry.level === "FAIL" || entry.level === "WARN").slice(-5).map((entry) => (
                    <p key={entry.seq}>{entry.message}</p>
                  ))
                ) : <p>Không có cảnh báo mới.</p>}
              </section>
            </div>
          )}

          {tab === "backups" && (
            <div className={styles.tabPanel} role="tabpanel">
              <AdminSearch id="admin-backup-search" label="Tìm bản Full Backup" value={search} onChange={setSearch} />
              <div className={styles.tableCard}>
                <h2>Full Backup</h2>
                {loading ? <p role="status">Đang tải...</p> : filteredBackups.length ? (
                  <table className={styles.dataTable}>
                    <thead><tr><th scope="col">Backup</th><th scope="col">Thời gian</th><th scope="col">Dung lượng</th><th scope="col">SHA256</th></tr></thead>
                    <tbody>{filteredBackups.map((item) => (
                      <tr key={item.backupId}><td>{item.backupId}</td><td>{formatDateTime(item.createdAt)}</td><td>{Math.round(item.sizeBytes / 1024 / 1024)} MB</td><td className={styles.hashCell}>{item.sha256}</td></tr>
                    ))}</tbody>
                  </table>
                ) : <p>Chưa có bản Full Backup.</p>}
              </div>
              <div className={styles.tableCard}>
                <h2>Binlog</h2>
                {binlogs.length ? (
                  <table className={styles.dataTable}>
                    <thead><tr><th scope="col">Tên file</th><th scope="col">Dung lượng</th><th scope="col">Thời gian</th></tr></thead>
                    <tbody>{binlogs.map((item) => <tr key={item.file}><td>{item.file}</td><td>{item.sizeBytes} bytes</td><td>{formatDateTime(item.lastModified)}</td></tr>)}</tbody>
                  </table>
                ) : <p>Chưa có Binlog đã archive.</p>}
              </div>
            </div>
          )}

          {tab === "drill" && (
            <div className={styles.tabPanel} role="tabpanel">
              <section className={styles.detailCard}>
                <h2>Trạng thái lần gần nhất</h2>
                <p>{drill.status === "NONE" ? "Chưa có diễn tập." : `${drill.status} · ${drill.durationMs ?? 0} ms`}</p>
                {drill.steps?.map((step) => (
                  <p key={step.name} className={styles.stepRow}><strong>{step.status}</strong> {step.name}: {step.detail}</p>
                ))}
                {drill.status === "FAIL" && <p className={styles.errorMessage}>{drill.failureReason}</p>}
              </section>
              <button type="button" disabled={busy || drill.status === "RUNNING"} onClick={() => setConfirmDrill(true)} className={styles.primaryAction}>
                Bắt đầu diễn tập
              </button>
              {drill.status === "RUNNING" && <p>Diễn tập đang chạy. Nút sẽ bật lại sau khi hoàn tất.</p>}
            </div>
          )}

          {tab === "restore" && (
            <div className={styles.tabPanel} role="tabpanel">
              <section className={styles.detailCard}>
                <h2>Khôi phục tới một thời điểm (PITR)</h2>
                <p>
                  Chọn Full Backup và thời điểm đích. Thao tác sẽ làm mới dữ liệu trong
                  mysql-recovery; MySQL chính không bị ghi đè.
                </p>
                <div className={styles.compareToolbar}>
                  <label htmlFor="pitr-backup">
                    Full Backup
                    <select
                      id="pitr-backup"
                      required
                      value={restoreBackupId}
                      onChange={(event) => {
                        setRestoreBackupId(event.target.value);
                        setRestoreTargetTime("");
                      }}
                    >
                      <option value="">Chọn Full Backup</option>
                      {backups.map((backup) => (
                        <option key={backup.backupId} value={backup.backupId}>
                          {backup.backupId} · {formatDateTime(backup.createdAt)}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label htmlFor="pitr-target-time">
                    Thời điểm cần khôi phục
                    <input
                      id="pitr-target-time"
                      type="datetime-local"
                      step={1}
                      required
                      min={dateTimeLocalValue(selectedRestoreBackup?.createdAt)}
                      max={dateTimeLocalValue(latestBinlog?.lastModified)}
                      value={restoreTargetTime}
                      onChange={(event) => setRestoreTargetTime(event.target.value)}
                    />
                  </label>
                </div>
                {selectedRestoreBackup && latestBinlog && (
                  <p>
                    Khoảng thời gian khả dụng: {formatRestoreTime(selectedRestoreBackup.createdAt)}
                    {" – "}
                    {formatRestoreTime(latestBinlog.lastModified)}.
                  </p>
                )}
                {!backups.length && <p>Chưa có Full Backup để khôi phục.</p>}
                {selectedRestoreBackup && !restoreBackupHasBinlog && (
                  <p role="alert" className={styles.errorMessage}>
                    Chưa có Binlog bắt đầu của bản backup này. Hãy archive Binlog trước khi PITR.
                  </p>
                )}
                {status?.operation === "restore_recovery" && status.operationStatus === "RUNNING" && (
                  <p role="status">Đang khôi phục vào recovery instance: {status.operationPhase ?? "đang xử lý"}.</p>
                )}
                {status?.lastRestore && (
                  <p>
                    PITR gần nhất: {formatRestoreTime(status.lastRestore.targetTime)} ·{" "}
                    {status.lastRestore.backupId}
                  </p>
                )}
                <button
                  type="button"
                  disabled={
                    busy ||
                    !selectedRestoreBackup ||
                    !restoreBackupHasBinlog ||
                    !restoreTimeValid
                  }
                  onClick={() => setConfirmRestore(true)}
                  className={styles.primaryAction}
                >
                  Khôi phục tới thời điểm đã chọn
                </button>
              </section>
            </div>
          )}

          {tab === "compare" && (
            <div className={styles.tabPanel} role="tabpanel">
              <div className={styles.compareToolbar}>
                <label>Schema<select value={schema} onChange={(event) => setSchema(event.target.value)}><option value="doan1_identity">doan1_identity</option><option value="doan1_profile">doan1_profile</option><option value="doan1_catalog">doan1_catalog</option><option value="doan1_booking">doan1_booking</option><option value="doan1_notification">doan1_notification</option><option value="doan1_review">doan1_review</option></select></label>
                <label>Tùy chọn bảng<input value={tables} onChange={(event) => setTables(event.target.value)} placeholder="users, providers" /></label>
                <button type="button" disabled={busy} onClick={() => void runCompare()} className={styles.primaryAction}>So sánh</button>
              </div>
              {compareResult && (
                <>
                  <table className={styles.dataTable} aria-label="Tóm tắt so sánh dữ liệu">
                    <thead><tr><th scope="col">Bảng</th><th scope="col">Primary</th><th scope="col">Recovery</th><th scope="col">Trạng thái</th></tr></thead>
                    <tbody>{compareResult.tables.map((table) => (
                      <tr key={table.name} className={selectedTable === table.name ? styles.selectedRow : undefined} onClick={() => setSelectedTable(table.name)}><td>{table.name}</td><td>{table.primaryRows}</td><td>{table.recoveryRows}</td><td>{table.status}</td></tr>
                    ))}</tbody>
                  </table>
                  {selected && (
                    <section className={styles.detailCard}>
                      <p>Chỉ đọc. Nội dung hiển thị cho Admin, cột nhạy cảm đã che.</p>
                      <h3>Dòng nghi bị xóa</h3>
                      {selected.missingInPrimary.map((row) => <p key={row.key}>{row.key}: {JSON.stringify(row.row)}</p>)}
                      <h3>Dòng mới ở primary</h3>
                      {selected.addedInPrimary.map((row) => <p key={row.key}>{row.key}</p>)}
                      <h3>Dòng bị sửa (tên cột)</h3>
                      {selected.changed.map((row) => <p key={row.key}>{row.key}: {row.columns.join(", ")}</p>)}
                      {selected.truncated && <p>Kết quả đã cắt ở giới hạn 50 dòng.</p>}
                    </section>
                  )}
                </>
              )}
            </div>
          )}
        </div>

        <aside className={styles.terminalPanel} aria-label="Khung nhật ký sao lưu">
          <div className={styles.terminalHeader}>
            <div><strong>Nhật ký</strong><span className={logConnected ? styles.statusConnected : styles.statusDisconnected} aria-label={logConnected ? "Polling thành công" : "Lỗi mạng"} /></div>
            <div className={styles.terminalActions}>
              <button type="button" onClick={() => setLogPaused((value) => !value)}>{logPaused ? "Tiếp tục cuộn" : "Tạm dừng cuộn"}</button>
              <button type="button" onClick={() => setLogs([])}>Xóa màn hình</button>
            </div>
          </div>
          <div className={styles.terminalLog} role="log" aria-live="polite">
            {logs.length ? logs.map((entry) => {
              const levelClass =
                entry.level === "OK" ? styles.logOk :
                entry.level === "FAIL" ? styles.logFail :
                entry.level === "WARN" ? styles.logWarn : styles.logInfo;
              const time = new Date(entry.timestamp).toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit", second: "2-digit", hour12: false });
              return <div key={entry.seq} className={levelClass}>[{time}] {entry.level.padEnd(4)} {entry.source.padEnd(7)} {entry.message}</div>;
            }) : <div className={styles.logInfo}>Chưa có nhật ký.</div>}
          </div>
        </aside>
      </section>
      <ConfirmDialog open={confirmDrill} title="Bắt đầu diễn tập restore?" description="Diễn tập tải Full Backup và nạp vào mysql-recovery. MySQL chính không bị ghi đè." confirmLabel="Bắt đầu diễn tập" loading={busy} onCancel={() => setConfirmDrill(false)} onConfirm={() => void startDrill()} />
      <ConfirmDialog
        open={confirmRestore}
        title="Xác nhận khôi phục PITR?"
        description="Thao tác sẽ xóa và dựng lại dữ liệu trên mysql-recovery theo thời điểm đã chọn. MySQL chính không bị ghi đè."
        confirmLabel="Khôi phục vào recovery"
        requireText="KHOI PHUC"
        loading={busy}
        onCancel={() => setConfirmRestore(false)}
        onConfirm={() => void startRestore()}
      >
        <p>
          Backup: {selectedRestoreBackup?.backupId ?? "—"}
          <br />
          Thời điểm: {restoreTargetTime ? formatRestoreTime(new Date(restoreTargetTime)) : "—"}
        </p>
      </ConfirmDialog>
    </main>
  );
}
