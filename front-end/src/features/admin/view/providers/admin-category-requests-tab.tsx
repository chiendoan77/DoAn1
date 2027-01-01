"use client";

import { Select } from "@/shared/ui/select";
import type { Dispatch, SetStateAction } from "react";
import type { CategoryRequest } from "@/features/admin/model/admin-types";
import type { PageResult } from "@/shared/model/api-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { Button } from "@/shared/ui/button";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { AdminSearch } from "@/shared/components/admin-search";

type Props = {
  categoryRequests: PageResult<CategoryRequest> | null;
  filteredCategoryRequests: CategoryRequest[];
  categories: ServiceCategory[];
  statusFilter: CategoryRequest["status"];
  requestPage: number;
  requestLoading: boolean;
  requestSearch: string;
  setStatusFilter: (status: CategoryRequest["status"]) => void;
  setRequestPage: Dispatch<SetStateAction<number>>;
  setRequestSearch: (value: string) => void;
  onApprove: (request: CategoryRequest) => void;
  onReject: (request: CategoryRequest) => void;
};

export function AdminCategoryRequestsTab({
  categoryRequests,
  filteredCategoryRequests,
  categories,
  statusFilter,
  requestPage,
  requestLoading,
  requestSearch,
  setStatusFilter,
  setRequestPage,
  setRequestSearch,
  onApprove,
  onReject,
}: Props) {
  return (
    <section
      id="category-requests-panel"
      role="tabpanel"
      aria-labelledby="category-requests-tab"
    >
      <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-text">Yêu cầu danh mục</h2>
          <p className="mt-1 text-sm text-muted">
            Duyệt hoặc từ chối từng danh mục độc lập với trạng thái hồ sơ.
          </p>
        </div>
        <label className="floating text-sm font-semibold text-text">
          <span>Trạng thái</span>
          <Select
            className="min-h-11 rounded-md border border-border bg-surface px-3"
            value={statusFilter}
            onChange={(event) => {
              setStatusFilter(event.target.value as CategoryRequest["status"]);
              setRequestPage(0);
            }}
          >
            <option value="PENDING">Chờ duyệt</option>
            <option value="APPROVED">Đã duyệt</option>
            <option value="REJECTED">Đã từ chối</option>
          </Select>
        </label>
      </div>
      <div className="mb-4">
        <AdminSearch
          id="admin-category-request-search"
          label="Tìm yêu cầu trong trang này"
          value={requestSearch}
          onChange={setRequestSearch}
        />
      </div>
      {requestLoading ? (
        <div
          className="space-y-3"
          role="status"
          aria-label="Đang tải yêu cầu danh mục"
        >
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : filteredCategoryRequests.length ? (
        <div className="space-y-3">
          {filteredCategoryRequests.map((request) => (
            <article
              key={`${request.providerId}-${request.categoryId}`}
              className="flex flex-col gap-4 rounded-lg border border-border bg-surface p-4 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="min-w-0">
                <h3 className="font-bold text-text">{request.providerName}</h3>
                <p className="mt-1 text-sm text-muted">
                  {categories.find(
                    (category) => category.id === request.categoryId,
                  )?.name ?? request.categoryId}
                  {" · "}Gửi{" "}
                  {new Date(request.requestedAt).toLocaleDateString("vi-VN")}
                </p>
                {request.rejectionReason && (
                  <p className="mt-1 text-sm text-danger">
                    Lý do từ chối: {request.rejectionReason}
                  </p>
                )}
              </div>
              {request.status === "PENDING" && (
                <div className="flex shrink-0 gap-2">
                  <Button type="button" onClick={() => onApprove(request)}>
                    Duyệt
                  </Button>
                  <Button
                    type="button"
                    variant="destructive"
                    onClick={() => onReject(request)}
                  >
                    Từ chối
                  </Button>
                </div>
              )}
            </article>
          ))}
        </div>
      ) : (
        <EmptyState
          title={
            (categoryRequests?.content.length ?? 0) > 0
              ? "Không tìm thấy yêu cầu phù hợp"
              : "Không có yêu cầu danh mục"
          }
          description={
            (categoryRequests?.content.length ?? 0) > 0
              ? "Thử từ khóa khác để tìm trong trang này."
              : "Yêu cầu theo trạng thái đã chọn sẽ xuất hiện tại đây."
          }
        />
      )}
      {categoryRequests && categoryRequests.totalPages > 1 && (
        <nav
          aria-label="Phân trang yêu cầu danh mục"
          className="mt-5 flex items-center justify-center gap-4"
        >
          <Button
            type="button"
            variant="secondary"
            disabled={requestPage === 0 || requestLoading}
            onClick={() => setRequestPage((current) => current - 1)}
          >
            Trước
          </Button>
          <span className="text-sm text-muted">
            Trang {requestPage + 1}/{categoryRequests.totalPages}
          </span>
          <Button
            type="button"
            variant="secondary"
            disabled={
              requestPage + 1 >= categoryRequests.totalPages || requestLoading
            }
            onClick={() => setRequestPage((current) => current + 1)}
          >
            Sau
          </Button>
        </nav>
      )}
    </section>
  );
}
