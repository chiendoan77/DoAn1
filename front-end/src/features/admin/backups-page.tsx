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

export function AdminBackupsPage() {
  const router = useRouter();
  const toast = useToast();
  const [backups, setBackups] = useState<Backup[]>([]);
  const [binlogs, setBinlogs] = useState<BackupBinlog[]>([]);
  const [status, setStatus] = useState<BackupStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [restoreBackupId, setRestoreBackupId] = useState("");
  const [targetTime, setTargetTime] = useState("");
  const [confirmRestore, setConfirmRestore] = useState(false);
  const [search, setSearch] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/backups");
        return;
      }
      const [backupPage, statusValue, binlogPage] = await Promise.all([
        apiRequest<PageResult<Backup>>("admin/backups"),
        apiRequest<BackupStatus>("admin/backups/status"),
        apiRequest<PageResult<BackupBinlog>>("admin/backups/binlogs"),
      ]);
      setBackups(backupPage.content);
      setStatus(statusValue);
      setBinlogs(binlogPage.content);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được trạng thái sao lưu.");
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => { void Promise.resolve().then(load); }, [load]);
  useEffect(() => {
    if (status?.operationStatus !== "RUNNING") return;
    const timer = window.setInterval(() => { void load(); }, 2000);
    return () => window.clearInterval(timer);
  }, [load, status?.operationStatus]);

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
    if (!restoreBackupId || !targetTime) {
      setError("Chọn bản backup và thời điểm khôi phục.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await apiRequest<{ jobId: string; status: string }>("admin/backups/restore", {
        method: "POST",
        body: JSON.stringify({
          backupId: restoreBackupId,
          targetTime: new Date(targetTime).toISOString(),
          target: "recovery",
          confirmed: true,
        }),
      });
      toast.success("Đã bắt đầu PITR trên recovery instance.");
      setConfirmRestore(false);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Khôi phục thất bại.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10">
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Sao lưu và khôi phục dữ liệu</h1>
        <p className="mt-2 text-sm text-muted">Full Backup được lưu trên Cloudflare R2. PITR trước tiên dựng dữ liệu trên MySQL recovery; thao tác ghi schema đã chọn về MySQL chính là bước riêng, có preview và xác nhận.</p>

        {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        <div className="mt-6 flex flex-wrap gap-3">
          <button type="button" disabled={busy || loading || status?.operationStatus === "RUNNING"} onClick={() => void createBackup()} className="min-h-11 rounded-md bg-brand-600 px-4 text-sm font-bold text-white disabled:opacity-50">
            Tạo Full Backup ngay
          </button>
        </div>

        <div className="mt-6 grid gap-4 md:grid-cols-3">
          <article className="rounded-lg border border-border bg-surface p-5">
            <h2 className="font-bold text-text">Full Backup gần nhất</h2>
            <p className="mt-2 text-sm text-muted">{status?.lastFullBackup?.createdAt ? new Date(status.lastFullBackup.createdAt).toLocaleString("vi-VN") : "Chưa có"}</p>
            {status?.lastFullBackupError && <p className="mt-2 text-sm text-danger">{status.lastFullBackupError}</p>}
          </article>
          <article className="rounded-lg border border-border bg-surface p-5">
            <h2 className="font-bold text-text">Archive Binary Log</h2>
            <p className="mt-2 text-sm text-muted">{binlogs.length} file đã lưu trên R2</p>
            {status?.lastBinlogArchiveError && <p className="mt-2 text-sm text-danger">{status.lastBinlogArchiveError}</p>}
          </article>
          <article className="rounded-lg border border-border bg-surface p-5">
            <h2 className="font-bold text-text">Lần restore gần nhất</h2>
            <p className="mt-2 text-sm text-muted">{status?.lastRestore?.targetTime ? new Date(status.lastRestore.targetTime).toLocaleString("vi-VN") : "Chưa có"}</p>
            {status?.lastRestoreError && <p className="mt-2 text-sm text-danger">{status.lastRestoreError}</p>}
          </article>
        </div>
        {status?.operationStatus && (
          <section aria-live="polite" className="mt-4 rounded-lg border border-border bg-surface p-5">
            <h2 className="font-bold text-text">Tác vụ: {status.operation === "full_backup" ? "Full Backup" : "PITR recovery"}</h2>
            <p className="mt-2 text-sm text-muted">
              Trạng thái: {status.operationStatus} · Giai đoạn: {status.operationPhase ?? "—"}
            </p>
            {status.operationError && <p role="alert" className="mt-2 text-sm text-danger">{status.operationError}</p>}
          </section>
        )}

        <div className="mt-6">
          <AdminSearch id="admin-backup-search" label="Tìm bản Full Backup" value={search} onChange={setSearch} />
        </div>
        <div className="mt-3 overflow-x-auto rounded-lg border border-border bg-surface">
          <h2 className="p-5 text-lg font-bold text-text">Bản Full Backup</h2>
          {loading ? (
            <p role="status" className="p-5 text-sm text-muted">Đang tải...</p>
          ) : filteredBackups.length ? (
            <table className="w-full min-w-[720px] text-left text-sm">
              <thead className="bg-bg text-xs uppercase text-muted"><tr><th className="p-4">Backup</th><th className="p-4">Thời gian</th><th className="p-4">Dung lượng</th><th className="p-4">SHA256</th></tr></thead>
              <tbody>
                {filteredBackups.map((item) => (
                  <tr key={item.backupId} className="border-t border-border">
                    <td className="p-4 font-semibold text-text">{item.backupId}</td>
                    <td className="p-4">{new Date(item.createdAt).toLocaleString("vi-VN")}</td>
                    <td className="p-4">{Math.round(item.sizeBytes / 1024 / 1024)} MB</td>
                    <td className="max-w-[280px] truncate p-4 font-mono text-xs" title={item.sha256}>{item.sha256}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : <p className="p-5 text-sm text-muted">{backups.length ? "Không tìm thấy bản backup phù hợp." : "Chưa có bản backup."}</p>}
        </div>

        <div className="mt-6 rounded-lg border border-border bg-surface p-5">
          <h2 className="text-lg font-bold text-text">Khôi phục Point-in-Time trên recovery instance</h2>
          <div className="mt-4 grid gap-4 md:grid-cols-2">
            <label className="text-sm font-semibold text-text">
              Full Backup
              <select value={restoreBackupId} onChange={(event) => setRestoreBackupId(event.target.value)} className="mt-2 min-h-11 w-full rounded-md border border-border bg-white px-3">
                <option value="">Chọn bản backup</option>
                {backups.map((item) => <option key={item.backupId} value={item.backupId}>{item.backupId}</option>)}
              </select>
            </label>
            <label className="text-sm font-semibold text-text">
              Thời điểm khôi phục
              <input type="datetime-local" value={targetTime} onChange={(event) => setTargetTime(event.target.value)} className="mt-2 min-h-11 w-full rounded-md border border-border bg-white px-3" />
            </label>
          </div>
          <button type="button" disabled={busy || status?.operationStatus === "RUNNING"} onClick={() => setConfirmRestore(true)} className="mt-5 min-h-11 rounded-md border border-danger bg-danger px-4 text-sm font-bold text-white hover:border-danger-700 hover:bg-danger-700 disabled:opacity-50">
            Xác nhận khôi phục PITR
          </button>
        </div>

      </section>
      <ConfirmDialog
        open={confirmRestore}
        title="Khôi phục dữ liệu?"
        description="Thao tác này restore trên MySQL recovery instance độc lập. Dữ liệu MySQL chính không bị ghi đè tự động."
        confirmLabel="Khôi phục trên recovery"
        loading={busy}
        onCancel={() => setConfirmRestore(false)}
        onConfirm={() => void startRestore()}
      />
    </main>
  );
}
