"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, AdminAccount, AdminProvider, PageResult, Provider, ServiceCategory, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { SafeImage } from "@/shared/ui/safe-image";
import { Button } from "@/shared/ui/button";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { useToast } from "@/shared/ui/toast";
import { AdminCreateProviderForm } from "./create-provider-form";
import { errorMessage, requestStatus } from "./admin-request";

const PAGE_SIZE = 20;

export function AdminProvidersPage() {
  const router = useRouter();
  const toast = useToast();
  const [pendingProviders, setPendingProviders] = useState<Provider[]>([]);
  const [providerPage, setProviderPage] = useState<PageResult<AdminProvider> | null>(null);
  const [eligibleAccounts, setEligibleAccounts] = useState<AdminAccount[]>([]);
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [approveProvider, setApproveProvider] = useState<Provider | null>(null);
  const [rejectProvider, setRejectProvider] = useState<Provider | null>(null);
  const [suspensionTarget, setSuspensionTarget] = useState<AdminProvider | null>(null);
  const [actionBusy, setActionBusy] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      const [pending, providers, users, serviceCategories] = await Promise.all([
        apiRequest<Provider[]>("admin/providers/pending"),
        apiRequest<PageResult<AdminProvider>>(`admin/providers?page=${page}&size=${PAGE_SIZE}`),
        apiRequest<PageResult<AdminAccount>>("admin/users?page=0&size=100"),
        apiRequest<ServiceCategory[]>("services/categories"),
      ]);
      setPendingProviders(pending);
      setProviderPage(providers);
      setEligibleAccounts(users.content.filter((user) => user.role === "PROVIDER" && user.status === "ACTIVE"));
      setCategories(serviceCategories);
    } catch (cause) {
      if (requestStatus(cause) === 401) router.replace("/login?next=/admin/providers");
      else setError(requestStatus(cause) === 403
        ? "Bạn không có quyền quản lý hồ sơ nhà cung cấp."
        : errorMessage(cause, "Không tải được dữ liệu nhà cung cấp."));
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => { void Promise.resolve().then(loadData); }, [loadData]);

  async function decide(provider: Provider, approved: boolean, reason?: string) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<Provider>(`admin/providers/${provider.id}/approval`, {
        method: "PATCH",
        body: JSON.stringify({ approved, reason: reason?.trim() || undefined }),
      });
      toast.success(approved ? "Đã duyệt hồ sơ nhà cung cấp." : "Đã từ chối hồ sơ nhà cung cấp.");
      setApproveProvider(null);
      setRejectProvider(null);
      setPendingProviders((current) => current.filter((item) => item.id !== provider.id));
      if (approved) await loadData();
    } catch (cause) {
      const message = requestStatus(cause) === 401
        ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
        : requestStatus(cause) === 403 ? "Bạn không có quyền duyệt hồ sơ nhà cung cấp." : errorMessage(cause, "Không cập nhật được hồ sơ.");
      setError(message);
      toast.error(message);
    } finally {
      setActionBusy(false);
    }
  }

  async function setSuspension() {
    if (!suspensionTarget) return;
    const suspended = !suspensionTarget.suspended;
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<void>(`admin/providers/${suspensionTarget.id}/suspension`, {
        method: "PATCH",
        body: JSON.stringify({ suspended }),
      });
      setProviderPage((current) => current && ({
        ...current,
        content: current.content.map((provider) => provider.id === suspensionTarget.id ? { ...provider, suspended } : provider),
      }));
      toast.success(suspended ? "Đã tạm khóa nhà cung cấp." : "Đã mở khóa nhà cung cấp.");
      setSuspensionTarget(null);
    } catch (cause) {
      const message = requestStatus(cause) === 401
        ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
        : requestStatus(cause) === 403 ? "Bạn không có quyền thay đổi trạng thái nhà cung cấp." : errorMessage(cause, "Không cập nhật được trạng thái.");
      setError(message);
      toast.error(message);
    } finally {
      setActionBusy(false);
    }
  }

  function handleCreated() {
    toast.success("Đã tạo hồ sơ nhà cung cấp ở trạng thái đã duyệt.");
    void loadData();
  }

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section className="mx-auto max-w-[1200px] space-y-10 px-4 py-8 sm:px-6 sm:py-10">
        <header>
          <p className="text-sm font-bold text-brand-600">Quản trị</p>
          <h1 className="mt-2 text-3xl font-bold text-text">Quản lý nhà cung cấp</h1>
          <p className="mt-2 text-sm text-muted">Duyệt hồ sơ đăng ký, quản lý trạng thái và tạo hồ sơ theo yêu cầu.</p>
          {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        </header>

        <section aria-labelledby="pending-providers-title">
          <h2 id="pending-providers-title" className="mb-4 text-xl font-bold text-text">Hồ sơ chờ duyệt</h2>
          {loading ? <div className="space-y-3"><Skeleton className="h-40" /><Skeleton className="h-40" /></div> : pendingProviders.length ? (
            <div className="space-y-4">
              {pendingProviders.map((provider) => (
                <article key={provider.id} className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:p-5">
                  <SafeImage className="h-40 w-full rounded-md object-cover sm:w-52" src={provider.imageUrl} alt={provider.fullName} />
                  <div className="min-w-0 flex-1">
                    <p className="text-xs font-semibold uppercase tracking-wide text-brand-600">{provider.categories.map((category) => category.name).join(" · ")}</p>
                    <h3 className="mt-1 text-lg font-bold text-text">{provider.fullName}</h3>
                    <p className="mt-1 text-sm text-muted">{provider.address}</p>
                    <p className="mt-3 whitespace-pre-wrap text-sm leading-6 text-muted">{provider.description}</p>
                    <div className="mt-4 flex flex-wrap gap-2">
                      <Button type="button" onClick={() => setApproveProvider(provider)}>Duyệt hồ sơ</Button>
                      <Button type="button" variant="secondary" onClick={() => setRejectProvider(provider)}>Từ chối</Button>
                    </div>
                  </div>
                </article>
              ))}
            </div>
          ) : <EmptyState title="Không có hồ sơ chờ duyệt" description="Hồ sơ đăng ký mới sẽ xuất hiện tại đây." />}
        </section>

        <AdminCreateProviderForm
          accounts={eligibleAccounts}
          categories={categories}
          onCreated={handleCreated}
          onUnauthorized={() => router.replace("/login?next=/admin/providers")}
          onForbidden={() => setError("Bạn không có quyền tạo hồ sơ nhà cung cấp.")}
        />

        <section aria-labelledby="all-providers-title">
          <h2 id="all-providers-title" className="mb-4 text-xl font-bold text-text">Tất cả hồ sơ</h2>
          {loading ? <div className="space-y-3"><Skeleton className="h-28" /><Skeleton className="h-28" /></div> : providerPage?.content.length ? (
            <div className="space-y-3">
              {providerPage.content.map((provider) => (
                <article key={provider.id} className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-4">
                    <SafeImage className="h-16 w-16 shrink-0 rounded-md object-cover" src={provider.imageUrl} alt={provider.fullName} />
                    <div className="min-w-0">
                      <h3 className="truncate font-bold text-text">{provider.fullName}</h3>
                      <p className="mt-1 text-sm text-muted">{provider.categories.map((category) => category.name).join(" · ")} · {provider.address}</p>
                      <p className="mt-1 text-xs text-muted">{provider.status === "APPROVED" ? "Đã duyệt" : provider.status === "PENDING" ? "Chờ duyệt" : "Đã từ chối"} · {provider.suspended ? "Đang tạm khóa" : "Đang hoạt động"}</p>
                    </div>
                  </div>
                  <Button type="button" variant={provider.suspended ? "secondary" : "destructive"} onClick={() => setSuspensionTarget(provider)}>
                    {provider.suspended ? "Mở khóa" : "Tạm khóa"}
                  </Button>
                </article>
              ))}
            </div>
          ) : <EmptyState title="Chưa có hồ sơ nhà cung cấp" description="Hồ sơ đã đăng ký sẽ xuất hiện tại đây." />}
          {providerPage && providerPage.totalPages > 1 && (
            <nav aria-label="Phân trang nhà cung cấp" className="mt-5 flex items-center justify-center gap-4">
              <Button type="button" variant="secondary" disabled={page === 0 || loading} onClick={() => setPage((current) => current - 1)}>Trước</Button>
              <span className="text-sm text-muted">Trang {page + 1}/{providerPage.totalPages}</span>
              <Button type="button" variant="secondary" disabled={page + 1 >= providerPage.totalPages || loading} onClick={() => setPage((current) => current + 1)}>Sau</Button>
            </nav>
          )}
        </section>
      </section>

      <ConfirmDialog
        open={approveProvider !== null}
        title={approveProvider ? `Duyệt hồ sơ “${approveProvider.fullName}”?` : "Duyệt hồ sơ?"}
        description="Hồ sơ sẽ xuất hiện công khai trong danh mục nhà cung cấp."
        confirmLabel="Duyệt hồ sơ"
        loading={actionBusy}
        onCancel={() => setApproveProvider(null)}
        onConfirm={() => approveProvider ? void decide(approveProvider, true) : undefined}
      />
      <ConfirmDialog
        open={rejectProvider !== null}
        title={rejectProvider ? `Từ chối hồ sơ “${rejectProvider.fullName}”?` : "Từ chối hồ sơ?"}
        description="Nhà cung cấp sẽ nhận thông báo và không xuất hiện trong danh sách công khai."
        confirmLabel="Từ chối hồ sơ"
        requireReason
        loading={actionBusy}
        onCancel={() => setRejectProvider(null)}
        onConfirm={(reason) => rejectProvider ? void decide(rejectProvider, false, reason) : undefined}
      />
      <ConfirmDialog
        open={suspensionTarget !== null}
        title={suspensionTarget?.suspended ? `Mở khóa ${suspensionTarget.fullName}?` : `Tạm khóa ${suspensionTarget?.fullName}?`}
        description={suspensionTarget?.suspended ? "Nhà cung cấp sẽ hoạt động công khai trở lại nếu hồ sơ đã được duyệt." : "Nhà cung cấp sẽ tạm ngừng xuất hiện trong kết quả dịch vụ công khai."}
        confirmLabel={suspensionTarget?.suspended ? "Mở khóa nhà cung cấp" : "Tạm khóa nhà cung cấp"}
        loading={actionBusy}
        onCancel={() => setSuspensionTarget(null)}
        onConfirm={() => void setSuspension()}
      />
    </main>
  );
}
