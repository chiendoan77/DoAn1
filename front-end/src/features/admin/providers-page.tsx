"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, AdminAccount, AdminProvider, CategoryRequest, PageResult, Provider, ServiceCategory, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { SafeImage } from "@/shared/ui/safe-image";
import { Button } from "@/shared/ui/button";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { useToast } from "@/shared/ui/toast";
import { AdminCreateProviderForm } from "./create-provider-form";
import { errorMessage, requestStatus } from "./admin-request";
import { AdminSearch, matchesAdminSearch } from "./admin-search";

const PAGE_SIZE = 20;

export function AdminProvidersPage() {
  const router = useRouter();
  const toast = useToast();
  const [pendingProviders, setPendingProviders] = useState<Provider[]>([]);
  const [providerPage, setProviderPage] = useState<PageResult<AdminProvider> | null>(null);
  const [eligibleAccounts, setEligibleAccounts] = useState<AdminAccount[]>([]);
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [activeTab, setActiveTab] = useState<"providers" | "category-requests">("providers");
  const [categoryRequests, setCategoryRequests] = useState<PageResult<CategoryRequest> | null>(null);
  const [requestStatusFilter, setRequestStatusFilter] = useState<CategoryRequest["status"]>("PENDING");
  const [requestPage, setRequestPage] = useState(0);
  const [requestLoading, setRequestLoading] = useState(false);
  const [approveCategoryRequest, setApproveCategoryRequest] = useState<CategoryRequest | null>(null);
  const [rejectCategoryRequest, setRejectCategoryRequest] = useState<CategoryRequest | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [approveProvider, setApproveProvider] = useState<Provider | null>(null);
  const [rejectProvider, setRejectProvider] = useState<Provider | null>(null);
  const [suspensionTarget, setSuspensionTarget] = useState<AdminProvider | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [pendingSearch, setPendingSearch] = useState("");
  const [providerSearch, setProviderSearch] = useState("");
  const [requestSearch, setRequestSearch] = useState("");
  const categoryNames = (categoryIds: string[]) => categoryIds
    .map((categoryId) => categories.find((category) => category.id === categoryId)?.name ?? categoryId)
    .join(" · ");
  const filteredPendingProviders = pendingProviders.filter((provider) =>
    matchesAdminSearch(pendingSearch, provider.fullName, provider.address, provider.description, categoryNames(provider.categoryIds)),
  );
  const filteredProviders = (providerPage?.content ?? []).filter((provider) =>
    matchesAdminSearch(providerSearch, provider.fullName, provider.address, provider.status, provider.suspended ? "đang tạm khóa" : "đang hoạt động", categoryNames(provider.categoryIds)),
  );
  const filteredCategoryRequests = (categoryRequests?.content ?? []).filter((request) =>
    matchesAdminSearch(
      requestSearch,
      request.providerName,
      request.categoryId,
      categories.find((category) => category.id === request.categoryId)?.name,
      request.status,
      request.rejectionReason,
      request.requestedAt,
    ),
  );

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
        apiRequest<ServiceCategory[]>("catalog/categories"),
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

  const loadCategoryRequests = useCallback(async () => {
    setRequestLoading(true);
    setError("");
    try {
      const result = await apiRequest<PageResult<CategoryRequest>>(
        `admin/providers/category-requests?status=${requestStatusFilter}&page=${requestPage}&size=${PAGE_SIZE}`,
      );
      setCategoryRequests(result);
    } catch (cause) {
      const message = requestStatus(cause) === 401
        ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
        : requestStatus(cause) === 403
          ? "Bạn không có quyền duyệt yêu cầu danh mục."
          : errorMessage(cause, "Không tải được yêu cầu danh mục.");
      setError(message);
    } finally {
      setRequestLoading(false);
    }
  }, [requestPage, requestStatusFilter, router]);

  useEffect(() => {
    if (activeTab === "category-requests") void Promise.resolve().then(loadCategoryRequests);
  }, [activeTab, loadCategoryRequests]);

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

  async function decideCategoryRequest(request: CategoryRequest, decision: "APPROVE" | "REJECT", reason?: string) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest(`admin/providers/${request.providerId}/categories/${encodeURIComponent(request.categoryId)}/approval`, {
        method: "PATCH",
        body: JSON.stringify({ decision, reason: decision === "REJECT" ? reason?.trim() : undefined }),
      });
      toast.success(decision === "APPROVE" ? "Đã duyệt danh mục nhà cung cấp." : "Đã từ chối yêu cầu danh mục.");
      setApproveCategoryRequest(null);
      setRejectCategoryRequest(null);
      await loadCategoryRequests();
    } catch (cause) {
      const message = requestStatus(cause) === 401
        ? (router.replace("/login?next=/admin/providers"), "Phiên đăng nhập đã hết hạn.")
        : requestStatus(cause) === 403
          ? "Bạn không có quyền duyệt yêu cầu danh mục."
          : errorMessage(cause, "Không cập nhật được yêu cầu danh mục.");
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
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 space-y-6 px-4 py-8 sm:px-6 sm:py-10">
        <header>
          <p className="text-sm font-bold text-brand-600">Quản trị</p>
          <h1 className="mt-2 text-3xl font-bold text-text">Quản lý nhà cung cấp</h1>
          <p className="mt-2 text-sm text-muted">Duyệt hồ sơ đăng ký, quản lý trạng thái và tạo hồ sơ theo yêu cầu.</p>
          {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        </header>

        <div role="tablist" aria-label="Quản lý nhà cung cấp" className="flex flex-wrap gap-2 border-b border-border">
          <button
            type="button"
            role="tab"
            id="providers-tab"
            aria-selected={activeTab === "providers"}
            aria-controls="providers-panel"
            onClick={() => setActiveTab("providers")}
            className={`min-h-11 border-b-2 px-4 text-sm font-semibold ${activeTab === "providers" ? "border-brand-600 text-brand-700" : "border-transparent text-muted"}`}
          >
            Hồ sơ nhà cung cấp
          </button>
          <button
            type="button"
            role="tab"
            id="category-requests-tab"
            aria-selected={activeTab === "category-requests"}
            aria-controls="category-requests-panel"
            onClick={() => setActiveTab("category-requests")}
            className={`min-h-11 border-b-2 px-4 text-sm font-semibold ${activeTab === "category-requests" ? "border-brand-600 text-brand-700" : "border-transparent text-muted"}`}
          >
            Yêu cầu danh mục
          </button>
        </div>

        {activeTab === "providers" ? (
          <div id="providers-panel" role="tabpanel" aria-labelledby="providers-tab" className="space-y-10">
        <section aria-labelledby="pending-providers-title">
          <h2 id="pending-providers-title" className="mb-4 text-xl font-bold text-text">Hồ sơ chờ duyệt</h2>
          <div className="mb-4">
            <AdminSearch id="admin-pending-provider-search" label="Tìm hồ sơ chờ duyệt" value={pendingSearch} onChange={setPendingSearch} />
          </div>
          {loading ? <div className="space-y-3"><Skeleton className="h-40" /><Skeleton className="h-40" /></div> : filteredPendingProviders.length ? (
            <div className="space-y-4">
              {filteredPendingProviders.map((provider) => (
                <article key={provider.id} className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:p-5">
                  <SafeImage className="h-40 w-full rounded-md object-cover sm:w-52" src={provider.imageUrl} alt={provider.fullName} />
                  <div className="min-w-0 flex-1">
                    <p className="text-xs font-semibold uppercase tracking-wide text-brand-600">{categoryNames(provider.categoryIds)}</p>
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
          ) : <EmptyState title={pendingProviders.length ? "Không tìm thấy hồ sơ phù hợp" : "Không có hồ sơ chờ duyệt"} description={pendingProviders.length ? "Thử từ khóa khác để tìm trong danh sách." : "Hồ sơ đăng ký mới sẽ xuất hiện tại đây."} />}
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
          <div className="mb-4">
            <AdminSearch id="admin-provider-search" label="Tìm hồ sơ trên trang này" value={providerSearch} onChange={setProviderSearch} />
          </div>
          {loading ? <div className="space-y-3"><Skeleton className="h-28" /><Skeleton className="h-28" /></div> : filteredProviders.length ? (
            <div className="space-y-3">
              {filteredProviders.map((provider) => (
                <article key={provider.id} className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-4">
                    <SafeImage className="h-16 w-16 shrink-0 rounded-md object-cover" src={provider.imageUrl} alt={provider.fullName} />
                    <div className="min-w-0">
                      <h3 className="truncate font-bold text-text">{provider.fullName}</h3>
                      <p className="mt-1 text-sm text-muted">{categoryNames(provider.categoryIds)} · {provider.address}</p>
                      <p className="mt-1 text-xs text-muted">{provider.status === "APPROVED" ? "Đã duyệt" : provider.status === "PENDING" ? "Chờ duyệt" : "Đã từ chối"} · {provider.suspended ? "Đang tạm khóa" : "Đang hoạt động"}</p>
                    </div>
                  </div>
                  <Button type="button" variant={provider.suspended ? "secondary" : "destructive"} onClick={() => setSuspensionTarget(provider)}>
                    {provider.suspended ? "Mở khóa" : "Tạm khóa"}
                  </Button>
                </article>
              ))}
            </div>
          ) : <EmptyState title={(providerPage?.content.length ?? 0) > 0 ? "Không tìm thấy hồ sơ phù hợp" : "Chưa có hồ sơ nhà cung cấp"} description={(providerPage?.content.length ?? 0) > 0 ? "Thử từ khóa khác để tìm trong trang này." : "Hồ sơ đã đăng ký sẽ xuất hiện tại đây."} />}
          {providerPage && providerPage.totalPages > 1 && (
            <nav aria-label="Phân trang nhà cung cấp" className="mt-5 flex items-center justify-center gap-4">
              <Button type="button" variant="secondary" disabled={page === 0 || loading} onClick={() => setPage((current) => current - 1)}>Trước</Button>
              <span className="text-sm text-muted">Trang {page + 1}/{providerPage.totalPages}</span>
              <Button type="button" variant="secondary" disabled={page + 1 >= providerPage.totalPages || loading} onClick={() => setPage((current) => current + 1)}>Sau</Button>
            </nav>
          )}
        </section>
          </div>
        ) : (
          <section id="category-requests-panel" role="tabpanel" aria-labelledby="category-requests-tab">
            <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
              <div>
                <h2 className="text-xl font-bold text-text">Yêu cầu danh mục</h2>
                <p className="mt-1 text-sm text-muted">Duyệt hoặc từ chối từng danh mục độc lập với trạng thái hồ sơ.</p>
              </div>
              <label className="grid gap-1 text-sm font-semibold text-text">
                Trạng thái
                <select
                  className="min-h-11 rounded-md border border-border bg-surface px-3"
                  value={requestStatusFilter}
                  onChange={(event) => {
                    setRequestStatusFilter(event.target.value as CategoryRequest["status"]);
                    setRequestPage(0);
                  }}
                >
                  <option value="PENDING">Chờ duyệt</option>
                  <option value="APPROVED">Đã duyệt</option>
                  <option value="REJECTED">Đã từ chối</option>
                </select>
              </label>
            </div>
            <div className="mb-4">
              <AdminSearch id="admin-category-request-search" label="Tìm yêu cầu trong trang này" value={requestSearch} onChange={setRequestSearch} />
            </div>
            {requestLoading ? (
              <div className="space-y-3" role="status" aria-label="Đang tải yêu cầu danh mục">
                <Skeleton className="h-24" /><Skeleton className="h-24" />
              </div>
            ) : filteredCategoryRequests.length ? (
              <div className="space-y-3">
                {filteredCategoryRequests.map((request) => (
                  <article key={`${request.providerId}-${request.categoryId}`} className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:items-center sm:justify-between">
                    <div className="min-w-0">
                      <h3 className="font-bold text-text">{request.providerName}</h3>
                      <p className="mt-1 text-sm text-muted">
                        {categories.find((category) => category.id === request.categoryId)?.name ?? request.categoryId}
                        {" · "}Gửi {new Date(request.requestedAt).toLocaleDateString("vi-VN")}
                      </p>
                      {request.rejectionReason && <p className="mt-1 text-sm text-danger">Lý do từ chối: {request.rejectionReason}</p>}
                    </div>
                    {request.status === "PENDING" && (
                      <div className="flex shrink-0 gap-2">
                        <Button type="button" onClick={() => setApproveCategoryRequest(request)}>Duyệt</Button>
                        <Button type="button" variant="secondary" onClick={() => setRejectCategoryRequest(request)}>Từ chối</Button>
                      </div>
                    )}
                  </article>
                ))}
              </div>
            ) : <EmptyState title={(categoryRequests?.content.length ?? 0) > 0 ? "Không tìm thấy yêu cầu phù hợp" : "Không có yêu cầu danh mục"} description={(categoryRequests?.content.length ?? 0) > 0 ? "Thử từ khóa khác để tìm trong trang này." : "Yêu cầu theo trạng thái đã chọn sẽ xuất hiện tại đây."} />}
            {categoryRequests && categoryRequests.totalPages > 1 && (
              <nav aria-label="Phân trang yêu cầu danh mục" className="mt-5 flex items-center justify-center gap-4">
                <Button type="button" variant="secondary" disabled={requestPage === 0 || requestLoading} onClick={() => setRequestPage((current) => current - 1)}>Trước</Button>
                <span className="text-sm text-muted">Trang {requestPage + 1}/{categoryRequests.totalPages}</span>
                <Button type="button" variant="secondary" disabled={requestPage + 1 >= categoryRequests.totalPages || requestLoading} onClick={() => setRequestPage((current) => current + 1)}>Sau</Button>
              </nav>
            )}
          </section>
        )}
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
        open={approveCategoryRequest !== null}
        title={approveCategoryRequest ? `Duyệt ${approveCategoryRequest.categoryId} cho ${approveCategoryRequest.providerName}?` : "Duyệt yêu cầu danh mục?"}
        description="Danh mục này sẽ được hiển thị công khai cho nhà cung cấp."
        confirmLabel="Duyệt danh mục"
        loading={actionBusy}
        onCancel={() => setApproveCategoryRequest(null)}
        onConfirm={() => approveCategoryRequest ? void decideCategoryRequest(approveCategoryRequest, "APPROVE") : undefined}
      />
      <ConfirmDialog
        open={rejectCategoryRequest !== null}
        title={rejectCategoryRequest ? `Từ chối ${rejectCategoryRequest.categoryId} cho ${rejectCategoryRequest.providerName}?` : "Từ chối yêu cầu danh mục?"}
        description="Nhà cung cấp sẽ nhận thông báo kèm lý do từ chối."
        confirmLabel="Từ chối danh mục"
        requireReason
        minReasonLength={1}
        loading={actionBusy}
        onCancel={() => setRejectCategoryRequest(null)}
        onConfirm={(reason) => rejectCategoryRequest ? void decideCategoryRequest(rejectCategoryRequest, "REJECT", reason) : undefined}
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
