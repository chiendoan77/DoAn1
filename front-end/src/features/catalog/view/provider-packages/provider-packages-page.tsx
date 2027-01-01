"use client";

import { Button } from "@/shared/ui/button";
import { Badge } from "@/shared/ui/badge";
import { FormField } from "@/shared/ui/form-field";
import { Textarea } from "@/shared/ui/textarea";
import { Select } from "@/shared/ui/select";
import styles from "./provider-packages-page.module.css";
import Link from "next/link";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { ProviderNav } from "@/shared/layout/provider-nav";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { ArrowLeft } from "lucide-react";
import { useProviderPackagesViewModel } from "@/features/catalog/view-model/use-provider-packages";

const statusLabels: Record<ServicePackage["status"], string> = {
  DRAFT: "Bản nháp",
  PENDING_APPROVAL: "Đang chờ duyệt",
  APPROVED: "Đã duyệt",
  REJECTED: "Bị từ chối",
  INACTIVE: "Đã ngừng hoạt động",
};

export function ProviderPackagesPage() {
  const {
    categories,
    packages,
    providerProfile,
    requiresApproval,
    editing,
    form,
    updateField,
    loading,
    saving,
    error,
    archivePackage,
    setArchivePackage,
    archiving,
    providerPhone,
    startEdit,
    resetForm,
    save,
    submitForApproval,
    archive,
  } = useProviderPackagesViewModel();

  return (
    <main id="main-content" className={styles.pageRoot}>
      <SiteHeader />
      <ProviderNav current="packages" />
      <section id="content-start" tabIndex={-1} className={styles.sectionBlock}>
        <Link className="action secondary" href="/history">
          <ArrowLeft className="mr-1 inline h-4 w-4" /> Quay lại tài khoản
        </Link>
        <p className={styles.supportingText}>Nhà cung cấp</p>
        <h1 className={styles.pageTitle}>Gói dịch vụ của tôi</h1>
        <p className={styles.supportingTextPrimary}>
          Gói mới và mọi thay đổi nội dung cần được Admin duyệt trước khi công
          khai.
        </p>
        {error && (
          <p role="alert" className={styles.supportingTextSecondary}>
            {error}
          </p>
        )}
        {!loading &&
          (!providerProfile || providerProfile.status !== "APPROVED") && (
            <p role="status" className={styles.supportingTextSecondary}>
              {providerProfile
                ? "Hồ sơ nhà cung cấp đang chờ Admin duyệt. Số điện thoại hiển thị trên gói sẽ lấy từ hồ sơ đã được duyệt."
                : "Bạn chưa có hồ sơ nhà cung cấp hoặc hồ sơ chưa có số điện thoại. Hãy hoàn tất hồ sơ trước khi tạo gói."}{" "}
              <Link href="/provider-dashboard/profile">Mở hồ sơ</Link>
            </p>
          )}

        <div className={styles.workspace}>
          <section className={styles.sectionBlockPrimary}>
            <h2 className={styles.sectionTitle}>
              {editing ? "Cập nhật gói" : "Tạo gói mới"}
            </h2>
            <form
              className={styles.form}
              onSubmit={(event) => void save(event)}
            >
              <label className={`floating ${styles.fieldLabel}`}>
                <span>Danh mục</span>
                <Select
                  required
                  disabled={!categories.length}
                  value={form.categoryId}
                  onChange={(event) =>
                    updateField("categoryId", event.target.value)
                  }
                  className={styles.selectInput}
                >
                  {!form.categoryId && (
                    <option value="" disabled>
                      {loading
                        ? "Đang tải danh mục…"
                        : categories.length
                          ? "Chọn lại danh mục"
                          : "Chưa có danh mục khả dụng"}
                    </option>
                  )}
                  {categories.map((category) => (
                    <option key={category.id} value={category.id}>
                      {category.name}
                    </option>
                  ))}
                </Select>
              </label>
              <label className={`floating ${styles.fieldLabel}`}>
                <span>Tên gói</span>
                <input
                  required
                  maxLength={120}
                  value={form.name}
                  onChange={(event) => updateField("name", event.target.value)}
                  className={styles.selectInput}
                />
              </label>
              <label className={`floating ${styles.fieldLabel}`}>
                <span>Giá cố định (VND)</span>
                <input
                  required
                  min="1"
                  max={9999999999}
                  step="1"
                  type="number"
                  value={form.price}
                  onChange={(event) => updateField("price", event.target.value)}
                  className={styles.selectInput}
                />
              </label>
              <label className={`floating ${styles.fieldLabel}`}>
                <span>Thời lượng (phút)</span>
                <input
                  required
                  min="1"
                  max={1440}
                  step="1"
                  type="number"
                  value={form.durationMinutes}
                  onChange={(event) =>
                    updateField("durationMinutes", event.target.value)
                  }
                  className={styles.selectInput}
                />
              </label>
              <label className={`floating ${styles.fieldLabelPrimary}`}>
                <span>Số điện thoại hiển thị trên gói</span>
                <input
                  type="tel"
                  readOnly
                  aria-label="Số điện thoại hiển thị trên gói"
                  aria-describedby="provider-phone-hint"
                  value={providerPhone}
                  className={styles.selectInput}
                />
                <span
                  id="provider-phone-hint"
                  className={styles.supportingTextPrimary}
                >
                  Ưu tiên số trong hồ sơ; nếu hồ sơ chưa có thì dùng số điện
                  thoại đã đăng ký. Muốn đổi số liên hệ, cập nhật tại{" "}
                  <Link href="/provider-dashboard/profile">
                    hồ sơ nhà cung cấp
                  </Link>
                  .
                </span>
              </label>
              <div className={styles.fieldLabelPrimary}>
                <FormField htmlFor="package-description" label="Mô tả">
                  <Textarea
                    id="package-description"
                    required
                    maxLength={1000}
                    rows={4}
                    value={form.description}
                    onChange={(event) =>
                      updateField("description", event.target.value)
                    }
                    className={styles.textArea}
                  />
                </FormField>
              </div>
              <div className={styles.container}>
                <Button
                  loading={saving}
                  disabled={
                    saving ||
                    !form.categoryId ||
                    !providerProfile ||
                    !providerPhone ||
                    (requiresApproval && providerProfile.status !== "APPROVED")
                  }
                >
                  {saving
                    ? "Đang lưu…"
                    : editing
                      ? "Lưu thay đổi"
                      : "Tạo bản nháp"}
                </Button>
                {editing && (
                  <Button variant="cancel" type="button" onClick={resetForm}>
                    Hủy sửa
                  </Button>
                )}
              </div>
            </form>
          </section>

          <section
            className={styles.sectionBlockSecondary}
            aria-labelledby="provider-package-list-title"
          >
            <h2
              id="provider-package-list-title"
              className={styles.sectionTitlePrimary}
            >
              Danh sách gói
            </h2>
            {loading ? (
              <p
                className="shimmer mt-5 rounded-lg p-5 text-sm text-muted"
                role="status"
              >
                Đang tải…
              </p>
            ) : packages.length === 0 ? (
              <p className={`empty-art ${styles.supportingTextCompact}`}>
                Bạn chưa tạo gói dịch vụ nào.
              </p>
            ) : (
              <div className={styles.containerPrimary}>
                {packages.map((servicePackage) => (
                  <article key={servicePackage.id} className={styles.card}>
                    <div className={styles.containerSecondary}>
                      <div>
                        <p className={styles.supportingTextMuted}>
                          {categories.find(
                            (category) =>
                              category.id === servicePackage.categoryId,
                          )?.name ?? servicePackage.categoryId}
                        </p>
                        <h3 className={styles.cardTitle}>
                          {servicePackage.name}
                        </h3>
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
                    <p className={styles.supportingTextPrimary}>
                      {servicePackage.description}
                    </p>
                    <p className={styles.supportingTextWide}>
                      {new Intl.NumberFormat("vi-VN").format(
                        servicePackage.price,
                      )}{" "}
                      ₫ · {servicePackage.durationMinutes} phút
                    </p>
                    {servicePackage.status === "REJECTED" &&
                      servicePackage.rejectionReason && (
                        <p className={styles.supportingTextNarrow}>
                          Lý do từ chối: {servicePackage.rejectionReason}
                        </p>
                      )}
                    <div className={styles.containerTertiary}>
                      {servicePackage.status !== "PENDING_APPROVAL" &&
                        servicePackage.status !== "INACTIVE" && (
                          <Button
                            variant="secondary"
                            type="button"
                            onClick={() => startEdit(servicePackage)}
                          >
                            Chỉnh sửa
                          </Button>
                        )}
                      {servicePackage.status === "DRAFT" && (
                        <Button
                          type="button"
                          onClick={() => void submitForApproval(servicePackage)}
                        >
                          Gửi duyệt
                        </Button>
                      )}
                      {(servicePackage.status === "DRAFT" ||
                        servicePackage.status === "REJECTED") && (
                        <Button
                          variant="destructive"
                          type="button"
                          onClick={() => setArchivePackage(servicePackage)}
                        >
                          Lưu trữ
                        </Button>
                      )}
                    </div>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>
      </section>
      <ConfirmDialog
        key={archivePackage?.id}
        open={archivePackage !== null}
        title={
          archivePackage
            ? `Lưu trữ "${archivePackage.name}"?`
            : "Lưu trữ gói?"
        }
        description="Gói sẽ biến mất khỏi danh sách của bạn. Bạn sẽ không thể chỉnh sửa hay gửi duyệt lại. Quản trị viên vẫn xem được lịch sử."
        confirmLabel="Lưu trữ"
        requireText={archivePackage?.name}
        loading={archiving}
        onCancel={() => setArchivePackage(null)}
        onConfirm={() =>
          archivePackage ? void archive(archivePackage) : undefined
        }
      />
    </main>
  );
}
