"use client";

import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { AdminSearch } from "@/shared/components/admin-search";
import { useAdminAccountsViewModel } from "@/features/admin/view-model/use-accounts";

export function AdminAccountsPage() {
  const {
    result,
    page,
    setPage,
    loading,
    busy,
    error,
    target,
    setTarget,
    search,
    setSearch,
    filteredAccounts,
    changeStatus,
  } = useAdminAccountsViewModel();

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section
        id="content-start"
        tabIndex={-1}
        className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10"
      >
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Quản lý tài khoản</h1>
        <p className="mt-2 text-sm text-muted">
          Xem tài khoản và tạm khóa hoặc kích hoạt người dùng.
        </p>
        {error && (
          <p
            role="alert"
            className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger"
          >
            {error}
          </p>
        )}
        <div className="mt-5">
          <AdminSearch
            id="admin-account-search"
            label="Tìm tài khoản trong trang này"
            value={search}
            onChange={setSearch}
          />
        </div>
        <div className="mt-6 overflow-x-auto rounded-lg border border-border bg-surface">
          {loading ? (
            <p role="status" className="shimmer p-6 text-sm text-muted">
              Đang tải tài khoản…
            </p>
          ) : filteredAccounts.length ? (
            <table className="w-full min-w-[760px] border-collapse text-left text-sm">
              <thead className="bg-bg text-xs uppercase tracking-wide text-muted">
                <tr>
                  <th className="p-4">Tài khoản</th>
                  <th className="p-4">Vai trò</th>
                  <th className="p-4">Ngày tạo</th>
                  <th className="p-4">Trạng thái</th>
                  <th className="p-4">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {filteredAccounts.map((item) => (
                  <tr
                    key={item.id}
                    className="border-t border-border transition-colors hover:bg-bg/70"
                  >
                    <td className="p-4">
                      <p className="font-semibold text-text">{item.fullName}</p>
                      <p className="mt-1 text-muted">
                        {item.email} · {item.phoneNumber}
                      </p>
                      <p className="mt-1 text-xs text-muted">
                        @{item.username}
                      </p>
                    </td>
                    <td className="p-4">{item.role}</td>
                    <td className="p-4">
                      {new Date(item.createdAt).toLocaleDateString("vi-VN")}
                    </td>
                    <td className="p-4">
                      <Badge
                        tone={item.status === "ACTIVE" ? "success" : "danger"}
                      >
                        {item.status === "ACTIVE"
                          ? "Đang hoạt động"
                          : "Đã tạm khóa"}
                      </Badge>
                    </td>
                    <td className="p-4">
                      {item.role === "ADMIN" ? (
                        <span className="text-xs text-muted">
                          Không áp dụng cho Admin
                        </span>
                      ) : (
                        <Button
                          variant={
                            item.status === "ACTIVE"
                              ? "destructive"
                              : "secondary"
                          }
                          type="button"
                          onClick={() => setTarget(item)}
                        >
                          {item.status === "ACTIVE" ? "Tạm khóa" : "Kích hoạt"}
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <p className="empty-art p-6 text-center text-sm text-muted">
              {result?.content.length
                ? "Không tìm thấy tài khoản phù hợp trên trang này."
                : "Chưa có tài khoản."}
            </p>
          )}
        </div>
        {result && result.totalPages > 1 && (
          <nav
            aria-label="Phân trang tài khoản"
            className="mt-5 flex items-center justify-center gap-4"
          >
            <Button
              variant="secondary"
              type="button"
              disabled={page === 0 || loading}
              onClick={() => setPage((value) => value - 1)}
            >
              Trước
            </Button>
            <span className="text-sm text-muted">
              Trang {page + 1}/{result.totalPages}
            </span>
            <Button
              variant="secondary"
              type="button"
              disabled={page + 1 >= result.totalPages || loading}
              onClick={() => setPage((value) => value + 1)}
            >
              Sau
            </Button>
          </nav>
        )}
      </section>
      <ConfirmDialog
        open={target !== null}
        title={
          target?.status === "ACTIVE"
            ? `Tạm khóa ${target?.fullName}?`
            : `Kích hoạt ${target?.fullName}?`
        }
        description="Thay đổi trạng thái sẽ được ghi vào lịch sử quản trị."
        confirmLabel={
          target?.status === "ACTIVE"
            ? "Tạm khóa tài khoản"
            : "Kích hoạt tài khoản"
        }
        requireReason
        loading={busy}
        onCancel={() => setTarget(null)}
        onConfirm={(reason) => void changeStatus(reason)}
      />
    </main>
  );
}
