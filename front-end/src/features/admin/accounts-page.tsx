"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, AdminAccount, PageResult, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useToast } from "@/shared/ui/toast";
import { AdminSearch, matchesAdminSearch } from "./admin-search";

const PAGE_SIZE = 20;

export function AdminAccountsPage() {
  const router = useRouter();
  const toast = useToast();
  const [result, setResult] = useState<PageResult<AdminAccount> | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [target, setTarget] = useState<AdminAccount | null>(null);
  const [search, setSearch] = useState("");

  const loadAccounts = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/accounts");
        return;
      }
      setResult(await apiRequest<PageResult<AdminAccount>>(`admin/users?page=${page}&size=${PAGE_SIZE}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được danh sách tài khoản.");
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => { void Promise.resolve().then(loadAccounts); }, [loadAccounts]);

  const filteredAccounts = (result?.content ?? []).filter((item) =>
    matchesAdminSearch(search, item.fullName, item.email, item.phoneNumber, item.username, item.role, item.status, item.id),
  );

  async function changeStatus(reason?: string) {
    if (!target || !reason) return;
    setBusy(true);
    try {
      const status = target.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE";
      await apiRequest<void>(`admin/users/${target.id}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status, reason }),
      });
      toast.success(status === "SUSPENDED" ? "Đã tạm khóa tài khoản." : "Đã kích hoạt tài khoản.");
      setTarget(null);
      await loadAccounts();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không cập nhật được trạng thái tài khoản.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10">
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Quản lý tài khoản</h1>
        <p className="mt-2 text-sm text-muted">Xem tài khoản và tạm khóa hoặc kích hoạt người dùng.</p>
        {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        <div className="mt-5">
          <AdminSearch id="admin-account-search" label="Tìm tài khoản trong trang này" value={search} onChange={setSearch} />
        </div>
        <div className="mt-6 overflow-x-auto rounded-lg border border-border bg-surface">
          {loading ? (
            <p role="status" className="p-6 text-sm text-muted">Đang tải tài khoản…</p>
          ) : filteredAccounts.length ? (
            <table className="w-full min-w-[760px] border-collapse text-left text-sm">
              <thead className="bg-bg text-xs uppercase tracking-wide text-muted">
                <tr><th className="p-4">Tài khoản</th><th className="p-4">Vai trò</th><th className="p-4">Ngày tạo</th><th className="p-4">Trạng thái</th><th className="p-4">Thao tác</th></tr>
              </thead>
              <tbody>
                {filteredAccounts.map((item) => (
                  <tr key={item.id} className="border-t border-border transition-colors hover:bg-bg/70">
                    <td className="p-4"><p className="font-semibold text-text">{item.fullName}</p><p className="mt-1 text-muted">{item.email} · {item.phoneNumber}</p><p className="mt-1 text-xs text-muted">@{item.username}</p></td>
                    <td className="p-4">{item.role}</td>
                    <td className="p-4">{new Date(item.createdAt).toLocaleDateString("vi-VN")}</td>
                    <td className="p-4"><span className={`rounded-full px-3 py-1 text-xs font-bold ${item.status === "ACTIVE" ? "bg-success-bg text-success" : "bg-danger-bg text-danger"}`}>{item.status === "ACTIVE" ? "Đang hoạt động" : "Đã tạm khóa"}</span></td>
                    <td className="p-4">
                      {item.role === "ADMIN" ? <span className="text-xs text-muted">Không áp dụng cho Admin</span> : (
                        <button type="button" onClick={() => setTarget(item)} className="min-h-10 rounded-md border border-border px-3 font-semibold text-brand-700 hover:bg-brand-50">
                          {item.status === "ACTIVE" ? "Tạm khóa" : "Kích hoạt"}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : <p className="p-6 text-sm text-muted">{result?.content.length ? "Không tìm thấy tài khoản phù hợp trên trang này." : "Chưa có tài khoản."}</p>}
        </div>
        {result && result.totalPages > 1 && (
          <nav aria-label="Phân trang tài khoản" className="mt-5 flex items-center justify-center gap-4">
            <button type="button" disabled={page === 0 || loading} onClick={() => setPage((value) => value - 1)} className="min-h-11 rounded-md border border-border px-4 disabled:opacity-50">Trước</button>
            <span className="text-sm text-muted">Trang {page + 1}/{result.totalPages}</span>
            <button type="button" disabled={page + 1 >= result.totalPages || loading} onClick={() => setPage((value) => value + 1)} className="min-h-11 rounded-md border border-border px-4 disabled:opacity-50">Sau</button>
          </nav>
        )}
      </section>
      <ConfirmDialog
        open={target !== null}
        title={target?.status === "ACTIVE" ? `Tạm khóa ${target?.fullName}?` : `Kích hoạt ${target?.fullName}?`}
        description="Thay đổi trạng thái sẽ được ghi vào lịch sử quản trị."
        confirmLabel={target?.status === "ACTIVE" ? "Tạm khóa tài khoản" : "Kích hoạt tài khoản"}
        requireReason
        loading={busy}
        onCancel={() => setTarget(null)}
        onConfirm={(reason) => void changeStatus(reason)}
      />
    </main>
  );
}
