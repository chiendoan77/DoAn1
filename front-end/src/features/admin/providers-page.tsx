"use client";

import { useState } from "react";
import { SiteHeader } from "@/shared/components/site-header";
import { AdminCategoryRequestsTab } from "./admin-category-requests-tab";
import { AdminProviderDialogs } from "./admin-provider-dialogs";
import { AdminProviderListTab } from "./admin-provider-list-tab";
import { matchesAdminSearch } from "./admin-search";
import { useAdminProviders } from "./use-admin-providers";

export function AdminProvidersPage() {
  const admin = useAdminProviders();
  const [pendingSearch, setPendingSearch] = useState("");
  const [providerSearch, setProviderSearch] = useState("");
  const [requestSearch, setRequestSearch] = useState("");
  const categoryNames = (categoryIds: string[]) =>
    categoryIds
      .map((categoryId) => admin.categories.find((category) => category.id === categoryId)?.name ?? categoryId)
      .join(" · ");
  const filteredPendingProviders = admin.pendingProviders.filter((provider) =>
    matchesAdminSearch(
      pendingSearch,
      provider.fullName,
      provider.address,
      provider.description,
      categoryNames(provider.categoryIds),
    ),
  );
  const filteredProviders = (admin.providerPage?.content ?? []).filter((provider) =>
    matchesAdminSearch(
      providerSearch,
      provider.fullName,
      provider.address,
      provider.status,
      provider.suspended ? "đang tạm khóa" : "đang hoạt động",
      categoryNames(provider.categoryIds),
    ),
  );
  const filteredCategoryRequests = (admin.categoryRequests?.content ?? []).filter((request) =>
    matchesAdminSearch(
      requestSearch,
      request.providerName,
      request.categoryId,
      admin.categories.find((category) => category.id === request.categoryId)?.name,
      request.status,
      request.rejectionReason,
      request.requestedAt,
    ),
  );

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section
        id="content-start"
        tabIndex={-1}
        className="mx-auto max-w-[1600px] scroll-mt-28 space-y-6 px-4 py-8 sm:px-6 sm:py-10"
      >
        <header>
          <p className="text-sm font-bold text-brand-600">Quản trị</p>
          <h1 className="mt-2 text-3xl font-bold text-text">Quản lý nhà cung cấp</h1>
          <p className="mt-2 text-sm text-muted">
            Duyệt hồ sơ đăng ký, quản lý trạng thái và tạo hồ sơ theo yêu cầu.
          </p>
          {admin.error && (
            <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">
              {admin.error}
            </p>
          )}
        </header>

        <div
          role="tablist"
          aria-label="Quản lý nhà cung cấp"
          className="flex flex-wrap gap-2 border-b border-border"
        >
          <button
            type="button"
            role="tab"
            id="providers-tab"
            aria-selected={admin.activeTab === "providers"}
            aria-controls="providers-panel"
            onClick={() => admin.setActiveTab("providers")}
            className={`min-h-11 border-b-2 px-4 text-sm font-semibold ${admin.activeTab === "providers" ? "border-brand-600 text-brand-700" : "border-transparent text-muted"}`}
          >
            Hồ sơ nhà cung cấp
          </button>
          <button
            type="button"
            role="tab"
            id="category-requests-tab"
            aria-selected={admin.activeTab === "category-requests"}
            aria-controls="category-requests-panel"
            onClick={() => admin.setActiveTab("category-requests")}
            className={`min-h-11 border-b-2 px-4 text-sm font-semibold ${admin.activeTab === "category-requests" ? "border-brand-600 text-brand-700" : "border-transparent text-muted"}`}
          >
            Yêu cầu danh mục
          </button>
        </div>

        {admin.activeTab === "providers" ? (
          <AdminProviderListTab
            pendingProviders={admin.pendingProviders}
            filteredPendingProviders={filteredPendingProviders}
            providerPage={admin.providerPage}
            filteredProviders={filteredProviders}
            eligibleAccounts={admin.eligibleAccounts}
            categories={admin.categories}
            loading={admin.loading}
            pendingSearch={pendingSearch}
            providerSearch={providerSearch}
            page={admin.page}
            categoryNames={categoryNames}
            setPendingSearch={setPendingSearch}
            setProviderSearch={setProviderSearch}
            setPage={admin.setPage}
            onCreated={admin.handleCreated}
            onUnauthorized={admin.redirectToLogin}
            onForbidden={() => admin.setError("Bạn không có quyền tạo hồ sơ nhà cung cấp.")}
            onApprove={admin.setApproveProvider}
            onReject={admin.setRejectProvider}
            onSuspend={admin.setSuspensionTarget}
          />
        ) : (
          <AdminCategoryRequestsTab
            categoryRequests={admin.categoryRequests}
            filteredCategoryRequests={filteredCategoryRequests}
            categories={admin.categories}
            statusFilter={admin.requestStatusFilter}
            requestPage={admin.requestPage}
            requestLoading={admin.requestLoading}
            requestSearch={requestSearch}
            setStatusFilter={admin.setRequestStatusFilter}
            setRequestPage={admin.setRequestPage}
            setRequestSearch={setRequestSearch}
            onApprove={admin.setApproveCategoryRequest}
            onReject={admin.setRejectCategoryRequest}
          />
        )}
      </section>

      <AdminProviderDialogs
        approveProvider={admin.approveProvider}
        rejectProvider={admin.rejectProvider}
        suspensionTarget={admin.suspensionTarget}
        approveCategoryRequest={admin.approveCategoryRequest}
        rejectCategoryRequest={admin.rejectCategoryRequest}
        actionBusy={admin.actionBusy}
        setApproveProvider={admin.setApproveProvider}
        setRejectProvider={admin.setRejectProvider}
        setSuspensionTarget={admin.setSuspensionTarget}
        setApproveCategoryRequest={admin.setApproveCategoryRequest}
        setRejectCategoryRequest={admin.setRejectCategoryRequest}
        decideProvider={admin.decide}
        decideCategoryRequest={admin.decideCategoryRequest}
        setSuspension={admin.setSuspension}
      />
    </main>
  );
}
