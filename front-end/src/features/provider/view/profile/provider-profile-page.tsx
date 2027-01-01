"use client";

import styles from "./provider-profile-page.module.css";
import Link from "next/link";
import { ProviderNav } from "@/shared/layout/provider-nav";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { ProviderProfileForm } from "./provider-profile-form";
import { ProviderProfileSummary } from "./provider-profile-summary";
import { useProviderProfile } from "@/features/provider/view-model/use-provider-profile";
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle,
  Clock,
  Image as ImageIcon,
  XCircle,
} from "lucide-react";

export function ProviderProfilePage() {
  const {
    profile,
    categories,
    form,
    setForm,
    selectedCategoryNames,
    additionalCategories,
    additionalCategoryIds,
    loading,
    saving,
    categoryActionLoading,
    error,
    imageError,
    showConfirm,
    setShowConfirm,
    confirmError,
    setConfirmError,
    previewUrl,
    goBack,
    handleSubmit,
    saveProfile,
    handleImageChange,
    toggleCategory,
    toggleAdditionalCategory,
    registerAdditionalCategories,
    withdrawCategory,
  } = useProviderProfile();

  const statusNotice = loading
    ? {
        className: styles.noticeInfo,
        icon: <Clock aria-hidden="true" />,
        label: "Đang tải",
        title: "Đang tải hồ sơ",
        message: "Vui lòng đợi trong giây lát.",
        detail: "",
      }
    : !profile
      ? {
          className: styles.noticeInfo,
          icon: <ImageIcon aria-hidden="true" />,
          label: "Bắt đầu",
          title: "Hoàn thiện hồ sơ nhà cung cấp",
          message: "Cập nhật thông tin để khách hàng hiểu rõ dịch vụ của bạn.",
          detail: "",
        }
      : profile.status === "APPROVED"
        ? {
            className: styles.noticeApproved,
            icon: <CheckCircle aria-hidden="true" />,
            label: "Đã duyệt",
            title: "Hồ sơ đã được phê duyệt",
            message:
              "Hồ sơ đang hiển thị với khách hàng và có thể nhận yêu cầu đặt lịch.",
            detail: "",
          }
        : profile.status === "PENDING"
          ? {
              className: styles.noticePending,
              icon: <Clock aria-hidden="true" />,
              label: "Đang xét duyệt",
              title: "Hồ sơ đang chờ Admin duyệt",
              message:
                "Hồ sơ tạm ẩn khỏi tìm kiếm công khai trong thời gian xét duyệt.",
              detail: "",
            }
          : {
              className: styles.noticeRejected,
              icon: <XCircle aria-hidden="true" />,
              label: "Cần cập nhật",
              title: "Hồ sơ cần chỉnh sửa",
              message: "Hãy xem lại thông tin và gửi hồ sơ để Admin duyệt lại.",
              detail: profile.rejectionReason
                ? `Lý do từ Admin: ${profile.rejectionReason}`
                : "Admin chưa cung cấp lý do cụ thể.",
            };

  return (
    <div className={styles.container}>
      <SiteHeader />
      <ProviderNav current="profile" />
      <main id="main-content" className={styles.wrapper}>
        <header id="content-start" tabIndex={-1} className={styles.pageHeader}>
          <Link
            href="/provider-dashboard/packages"
            className="action secondary"
          >
            <ArrowLeft aria-hidden="true" />
            <span>Về quản lý gói dịch vụ</span>
          </Link>
          <p className={styles.badgeHeader}>Nhà cung cấp dịch vụ</p>
          <h1 className={styles.title}>Hồ sơ nhà cung cấp</h1>
          <p className={styles.subtitle}>
            Cập nhật thông tin giới thiệu, hình ảnh và khu vực hoạt động của
            bạn.
          </p>
        </header>

        <div className={styles.profileLayout}>
          <ProviderProfileSummary
            form={form}
            previewUrl={previewUrl}
            selectedCategoryNames={selectedCategoryNames}
          />

          <div className={styles.profileContent}>
            {!loading && profile?.status !== "APPROVED" && (
              <section
                className={`${styles.statusNotice} ${statusNotice.className}`}
                role="status"
                aria-live="polite"
              >
                <span className={styles.noticeIcon}>{statusNotice.icon}</span>
                <div className={styles.noticeContent}>
                  <span className={styles.noticeLabel}>
                    {statusNotice.label}
                  </span>
                  <h2>{statusNotice.title}</h2>
                  <p>{statusNotice.message}</p>
                  {statusNotice.detail && (
                    <p className={styles.noticeDetail}>{statusNotice.detail}</p>
                  )}
                </div>
              </section>
            )}

            {error && (
              <div className={styles.errorBox} role="alert">
                <AlertTriangle aria-hidden="true" />
                <p>{error}</p>
              </div>
            )}

            <ProviderProfileForm
              profile={profile}
              categories={categories}
              form={form}
              setForm={setForm}
              loading={loading}
              saving={saving}
              categoryActionLoading={categoryActionLoading}
              imageError={imageError}
              previewUrl={previewUrl}
              additionalCategoryIds={additionalCategoryIds}
              additionalCategories={additionalCategories}
              onSubmit={handleSubmit}
              onCancel={goBack}
              onToggleCategory={toggleCategory}
              onToggleAdditionalCategory={toggleAdditionalCategory}
              onRegisterAdditionalCategories={() =>
                void registerAdditionalCategories()
              }
              onWithdrawCategory={(categoryId) =>
                void withdrawCategory(categoryId)
              }
              onImageChange={handleImageChange}
            />
          </div>
        </div>
      </main>

      <ConfirmDialog
        open={showConfirm}
        title="Xác nhận cập nhật hồ sơ"
        description="Hồ sơ của bạn hiện đang ở trạng thái ĐÃ DUYỆT (APPROVED). Theo quy định DEC-009, khi cập nhật thông tin, hồ sơ sẽ chuyển về trạng thái CHỜ DUYỆT (PENDING) và tạm thời không hiển thị công khai. Bạn có chắc chắn muốn tiếp tục?"
        confirmLabel="Đồng ý cập nhật"
        cancelLabel="Xem lại"
        loading={saving}
        onConfirm={() => void saveProfile(true)}
        onCancel={() => {
          setShowConfirm(false);
          setConfirmError("");
        }}
      >
        {confirmError && (
          <p
            role="alert"
            className="mb-4 rounded-md border border-danger/30 bg-danger-bg p-3 text-sm text-danger"
          >
            {confirmError}
          </p>
        )}
      </ConfirmDialog>
    </div>
  );
}
