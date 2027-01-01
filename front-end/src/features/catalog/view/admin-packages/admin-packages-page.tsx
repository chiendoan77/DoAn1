"use client";

import { Button } from "@/shared/ui/button";
import { Badge } from "@/shared/ui/badge";
import styles from "./admin-packages-page.module.css";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { AdminSearch } from "@/shared/components/admin-search";
import type { PackageApproval } from "@/features/catalog/model/package-approval";
import {
  useAdminPackagesViewModel,
  statusLabels,
} from "@/features/catalog/view-model/use-admin-packages";

const actionLabels: Record<string, string> = {
  CREATED: "Tạo gói",
  UPDATED: "Cập nhật",
  EDITED_AFTER_REJECTION: "Chỉnh sửa sau khi bị từ chối",
  EDITED_AFTER_INACTIVATION: "Chỉnh sửa sau khi ngừng hoạt động",
  SUBMITTED: "Gửi duyệt",
  RESUBMITTED: "Gửi duyệt lại",
  APPROVED: "Duyệt gói",
  REJECTED: "Từ chối",
  DEACTIVATED: "Ngừng hoạt động",
  DELETED: "Đã xóa khỏi danh sách",
};

function formatDateTime(value: string) {
  return new Intl.DateTimeFormat("vi-VN", {
    dateStyle: "short",
    timeStyle: "short",
  }).format(new Date(value));
}

function PackageHistory({ items }: { items: PackageApproval[] }) {
  if (!items.length) return <p>Chưa có lịch sử cho gói này.</p>;
  return (
    <ol className={styles.orderedList} aria-label="Lịch sử gói dịch vụ">
      {items.map((item) => (
        <li key={item.id} className={styles.listItem}>
          <span className={styles.inlineLabelPrimary}>
            {actionLabels[item.action] ?? "Cập nhật"}
          </span>{" "}
          · {formatDateTime(item.createdAt)} · Phiên bản {item.packageVersion}
          {item.reason ? ` · ${item.reason}` : ""}
          {item.action === "DELETED" && (
            <p className="break-all">Tài khoản thực hiện · {item.actorId}</p>
          )}
        </li>
      ))}
    </ol>
  );
}

export function AdminPackagesPage() {
  const {
    packages,
    allPackages,
    setAllPackages,
    history,
    loading,
    error,
    approvePackage,
    setApprovePackage,
    rejectPackage,
    setRejectPackage,
    deactivatePackage,
    setDeactivatePackage,
    actionBusy,
    search,
    setSearch,
    filteredPackages,
    historyLookupId,
    approve,
    reject,
    deactivate,
    showHistory,
  } = useAdminPackagesViewModel();

  return (
    <main id="main-content" className={styles.pageRoot}>
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className={styles.sectionBlock}>
        <p className={styles.supportingText}>Quản trị</p>
        <h1 className={styles.pageTitle}>Kiểm duyệt gói dịch vụ</h1>
        <p className={styles.supportingTextPrimary}>
          Chỉ gói được duyệt mới hiển thị công khai cho khách hàng.
        </p>
        <div className={styles.container}>
          <button
            onClick={() => setAllPackages(false)}
            aria-pressed={!allPackages}
            className={`${styles.filterButton} ${!allPackages ? styles.filterButtonActive : styles.filterButtonInactive}`}
          >
            Chờ duyệt
          </button>
          <button
            onClick={() => setAllPackages(true)}
            aria-pressed={allPackages}
            className={`${styles.filterButton} ${allPackages ? styles.filterButtonActive : styles.filterButtonInactive}`}
          >
            Tất cả
          </button>
        </div>
        <div className="mt-4">
          <AdminSearch
            id="admin-package-search"
            label="Tìm gói dịch vụ trong danh sách"
            value={search}
            onChange={setSearch}
          />
          <p className="mt-2 text-sm text-muted">
            Nhập đủ mã gói để tra lịch sử, kể cả khi gói đã được lưu trữ.
          </p>
        </div>
        {error && (
          <p role="alert" className={styles.supportingTextSecondary}>
            {error}
          </p>
        )}
        {loading ? (
          <p
            className="shimmer mt-5 rounded-lg p-5 text-sm text-muted"
            role="status"
          >
            Đang tải…
          </p>
        ) : historyLookupId ? (
          <section
            className={`mt-5 ${styles.card}`}
            aria-label="Tra lịch sử theo mã gói"
          >
            <p className="mb-3 break-all">Mã gói · {historyLookupId}</p>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => void showHistory(historyLookupId)}
            >
              Tra lịch sử theo mã
            </Button>
            {history[historyLookupId] && (
              <PackageHistory items={history[historyLookupId]} />
            )}
          </section>
        ) : filteredPackages.length === 0 ? (
          <p className={`empty-art ${styles.supportingTextCompact}`}>
            {packages.length
              ? "Không tìm thấy gói phù hợp với từ khóa."
              : "Không có gói dịch vụ cần hiển thị."}
          </p>
        ) : (
          <div className={styles.containerPrimary}>
            {filteredPackages.map((servicePackage) => (
              <article key={servicePackage.id} className={styles.card}>
                <div className={styles.containerSecondary}>
                  <div>
                    <p className={styles.supportingTextMuted}>
                      Gói dịch vụ đã đăng ký
                    </p>
                    <h2 className={styles.sectionTitle}>
                      {servicePackage.name}
                    </h2>
                  </div>
                  <Badge
                    tone={
                      servicePackage.status === "APPROVED"
                        ? "success"
                        : servicePackage.status === "PENDING_APPROVAL"
                          ? "warning"
                          : servicePackage.status === "REJECTED"
                            ? "danger"
                            : "info"
                    }
                  >
                    {statusLabels[servicePackage.status]}
                  </Badge>
                </div>
                <p className={styles.supportingTextWide}>
                  {servicePackage.description}
                </p>
                <p className={styles.supportingTextNarrow}>
                  {new Intl.NumberFormat("vi-VN").format(servicePackage.price)}{" "}
                  ₫ · {servicePackage.durationMinutes} phút ·{" "}
                  {servicePackage.providerPhone}
                </p>
                <div className={styles.containerTertiary}>
                  {servicePackage.status === "PENDING_APPROVAL" && (
                    <>
                      <Button
                        size="sm"
                        onClick={() => setApprovePackage(servicePackage)}
                      >
                        Duyệt
                      </Button>
                      <Button
                        variant="destructive"
                        size="sm"
                        onClick={() => setRejectPackage(servicePackage)}
                      >
                        Từ chối
                      </Button>
                    </>
                  )}
                  {servicePackage.status === "APPROVED" && (
                    <Button
                      variant="destructive"
                      size="sm"
                      onClick={() => setDeactivatePackage(servicePackage)}
                    >
                      Ngừng hoạt động
                    </Button>
                  )}
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => void showHistory(servicePackage.id)}
                  >
                    Lịch sử duyệt
                  </Button>
                </div>
                {history[servicePackage.id] && (
                  <PackageHistory items={history[servicePackage.id]} />
                )}
              </article>
            ))}
          </div>
        )}
      </section>
      <ConfirmDialog
        open={approvePackage !== null}
        title={
          approvePackage ? `Duyệt gói "${approvePackage.name}"?` : "Duyệt gói?"
        }
        description="Gói sẽ hiển thị công khai cho khách hàng sau khi được duyệt."
        confirmLabel="Duyệt gói"
        loading={actionBusy}
        onCancel={() => setApprovePackage(null)}
        onConfirm={() =>
          approvePackage ? void approve(approvePackage) : undefined
        }
      />
      <ConfirmDialog
        open={rejectPackage !== null}
        title={
          rejectPackage
            ? `Từ chối gói "${rejectPackage.name}"?`
            : "Từ chối gói?"
        }
        description="Nhà cung cấp sẽ nhận thông báo cùng lý do từ chối."
        confirmLabel="Từ chối gói"
        requireReason
        loading={actionBusy}
        onCancel={() => setRejectPackage(null)}
        onConfirm={(reason) =>
          rejectPackage ? void reject(rejectPackage, reason) : undefined
        }
      />
      <ConfirmDialog
        open={deactivatePackage !== null}
        title={
          deactivatePackage
            ? `Ngừng hoạt động "${deactivatePackage.name}"?`
            : "Ngừng hoạt động gói?"
        }
        description="Gói sẽ ngừng hiển thị công khai; các lịch hẹn đã tạo không bị ảnh hưởng."
        confirmLabel="Ngừng hoạt động"
        requireText={deactivatePackage?.name}
        loading={actionBusy}
        onCancel={() => setDeactivatePackage(null)}
        onConfirm={() =>
          deactivatePackage ? void deactivate(deactivatePackage) : undefined
        }
      />
    </main>
  );
}
