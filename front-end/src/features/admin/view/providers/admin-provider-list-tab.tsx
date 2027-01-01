"use client";

import { Badge } from "@/shared/ui/badge";
import type { Dispatch, SetStateAction } from "react";
import type {
  AdminAccount,
  AdminProvider,
} from "@/features/admin/model/admin-types";
import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { SafeImage } from "@/shared/ui/safe-image";
import { Button } from "@/shared/ui/button";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { AdminCreateProviderForm } from "./create-provider-form";
import { AdminSearch } from "@/shared/components/admin-search";

type Props = {
  pendingProviders: Provider[];
  filteredPendingProviders: Provider[];
  providerPage: PageResult<AdminProvider> | null;
  filteredProviders: AdminProvider[];
  eligibleAccounts: AdminAccount[];
  categories: ServiceCategory[];
  loading: boolean;
  pendingSearch: string;
  providerSearch: string;
  page: number;
  categoryNames: (categoryIds: string[]) => string;
  setPendingSearch: (value: string) => void;
  setProviderSearch: (value: string) => void;
  setPage: Dispatch<SetStateAction<number>>;
  onCreated: () => void;
  onUnauthorized: () => void;
  onForbidden: () => void;
  onApprove: (provider: Provider) => void;
  onReject: (provider: Provider) => void;
  onSuspend: (provider: AdminProvider) => void;
};

export function AdminProviderListTab({
  pendingProviders,
  filteredPendingProviders,
  providerPage,
  filteredProviders,
  eligibleAccounts,
  categories,
  loading,
  pendingSearch,
  providerSearch,
  page,
  categoryNames,
  setPendingSearch,
  setProviderSearch,
  setPage,
  onCreated,
  onUnauthorized,
  onForbidden,
  onApprove,
  onReject,
  onSuspend,
}: Props) {
  return (
    <div
      id="providers-panel"
      role="tabpanel"
      aria-labelledby="providers-tab"
      className="space-y-10"
    >
      <section aria-labelledby="pending-providers-title">
        <h2
          id="pending-providers-title"
          className="mb-4 text-xl font-bold text-text"
        >
          Hồ sơ chờ duyệt
        </h2>
        <div className="mb-4">
          <AdminSearch
            id="admin-pending-provider-search"
            label="Tìm hồ sơ chờ duyệt"
            value={pendingSearch}
            onChange={setPendingSearch}
          />
        </div>
        {loading ? (
          <div className="space-y-3">
            <Skeleton className="h-40" />
            <Skeleton className="h-40" />
          </div>
        ) : filteredPendingProviders.length ? (
          <div className="space-y-4">
            {filteredPendingProviders.map((provider) => (
              <article
                key={provider.id}
                className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:p-5"
              >
                <SafeImage
                  className="h-40 w-full rounded-md object-cover sm:w-52"
                  src={provider.imageUrl}
                  alt={provider.fullName}
                />
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-semibold uppercase tracking-wide text-brand-600">
                    {categoryNames(provider.categoryIds)}
                  </p>
                  <h3 className="mt-1 text-lg font-bold text-text">
                    {provider.fullName}
                  </h3>
                  <p className="mt-1 text-sm text-muted">{provider.address}</p>
                  <p className="mt-3 whitespace-pre-wrap text-sm leading-6 text-muted">
                    {provider.description}
                  </p>
                  <div className="mt-4 flex flex-wrap gap-2">
                    <Button type="button" onClick={() => onApprove(provider)}>
                      Duyệt hồ sơ
                    </Button>
                    <Button
                      type="button"
                      variant="destructive"
                      onClick={() => onReject(provider)}
                    >
                      Từ chối
                    </Button>
                  </div>
                </div>
              </article>
            ))}
          </div>
        ) : (
          <EmptyState
            title={
              pendingProviders.length
                ? "Không tìm thấy hồ sơ phù hợp"
                : "Không có hồ sơ chờ duyệt"
            }
            description={
              pendingProviders.length
                ? "Thử từ khóa khác để tìm trong danh sách."
                : "Hồ sơ đăng ký mới sẽ xuất hiện tại đây."
            }
          />
        )}
      </section>

      <AdminCreateProviderForm
        accounts={eligibleAccounts}
        categories={categories}
        onCreated={onCreated}
        onUnauthorized={onUnauthorized}
        onForbidden={onForbidden}
      />

      <section aria-labelledby="all-providers-title">
        <h2
          id="all-providers-title"
          className="mb-4 text-xl font-bold text-text"
        >
          Tất cả hồ sơ
        </h2>
        <div className="mb-4">
          <AdminSearch
            id="admin-provider-search"
            label="Tìm hồ sơ trên trang này"
            value={providerSearch}
            onChange={setProviderSearch}
          />
        </div>
        {loading ? (
          <div className="space-y-3">
            <Skeleton className="h-28" />
            <Skeleton className="h-28" />
          </div>
        ) : filteredProviders.length ? (
          <div className="space-y-3">
            {filteredProviders.map((provider) => (
              <article
                key={provider.id}
                className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="flex min-w-0 items-center gap-4">
                  <SafeImage
                    className="h-16 w-16 shrink-0 rounded-md object-cover"
                    src={provider.imageUrl}
                    alt={provider.fullName}
                  />
                  <div className="min-w-0">
                    <h3 className="truncate font-bold text-text">
                      {provider.fullName}
                    </h3>
                    <p className="mt-1 text-sm text-muted">
                      {categoryNames(provider.categoryIds)} · {provider.address}
                    </p>
                    <p className="mt-1 text-xs text-muted">
                      <Badge
                        tone={
                          provider.status === "APPROVED"
                            ? "success"
                            : provider.status === "PENDING"
                              ? "warning"
                              : "danger"
                        }
                      >
                        {provider.status === "APPROVED"
                          ? "Đã duyệt"
                          : provider.status === "PENDING"
                            ? "Chờ duyệt"
                            : "Đã từ chối"}
                      </Badge>{" "}
                      ·{" "}
                      {provider.suspended ? "Đang tạm khóa" : "Đang hoạt động"}
                    </p>
                  </div>
                </div>
                <Button
                  type="button"
                  variant={provider.suspended ? "secondary" : "destructive"}
                  onClick={() => onSuspend(provider)}
                >
                  {provider.suspended ? "Mở khóa" : "Tạm khóa"}
                </Button>
              </article>
            ))}
          </div>
        ) : (
          <EmptyState
            title={
              (providerPage?.content.length ?? 0) > 0
                ? "Không tìm thấy hồ sơ phù hợp"
                : "Chưa có hồ sơ nhà cung cấp"
            }
            description={
              (providerPage?.content.length ?? 0) > 0
                ? "Thử từ khóa khác để tìm trong trang này."
                : "Hồ sơ đã đăng ký sẽ xuất hiện tại đây."
            }
          />
        )}
        {providerPage && providerPage.totalPages > 1 && (
          <nav
            aria-label="Phân trang nhà cung cấp"
            className="mt-5 flex items-center justify-center gap-4"
          >
            <Button
              type="button"
              variant="secondary"
              disabled={page === 0 || loading}
              onClick={() => setPage((current) => current - 1)}
            >
              Trước
            </Button>
            <span className="text-sm text-muted">
              Trang {page + 1}/{providerPage.totalPages}
            </span>
            <Button
              type="button"
              variant="secondary"
              disabled={page + 1 >= providerPage.totalPages || loading}
              onClick={() => setPage((current) => current + 1)}
            >
              Sau
            </Button>
          </nav>
        )}
      </section>
    </div>
  );
}
