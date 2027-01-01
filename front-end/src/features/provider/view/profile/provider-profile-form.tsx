"use client";

import { Button } from "@/shared/ui/button";
import { Textarea } from "@/shared/ui/textarea";
import type { Dispatch, FormEvent, SetStateAction } from "react";
import type { OwnProviderProfile } from "@/shared/model/profile-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { ProfileImageComparison } from "@/shared/components/profile-image-comparison";
import { ProviderProfileCategories } from "./provider-profile-categories";
import type { ProfileFormData } from "@/features/provider/model/provider-profile-types";
import styles from "./provider-profile-page.module.css";

type Props = {
  profile: OwnProviderProfile | null;
  categories: ServiceCategory[];
  form: ProfileFormData;
  setForm: Dispatch<SetStateAction<ProfileFormData>>;
  loading: boolean;
  saving: boolean;
  categoryActionLoading: boolean;
  imageError: string;
  previewUrl: string | null;
  additionalCategoryIds: string[];
  additionalCategories: ServiceCategory[];
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
  onCancel: () => void;
  onToggleCategory: (categoryId: string) => void;
  onToggleAdditionalCategory: (categoryId: string) => void;
  onRegisterAdditionalCategories: () => void;
  onWithdrawCategory: (categoryId: string) => void;
  onImageChange: (file: File | null) => void;
};

export function ProviderProfileForm({
  profile,
  categories,
  form,
  setForm,
  loading,
  saving,
  categoryActionLoading,
  imageError,
  previewUrl,
  additionalCategoryIds,
  additionalCategories,
  onSubmit,
  onCancel,
  onToggleCategory,
  onToggleAdditionalCategory,
  onRegisterAdditionalCategories,
  onWithdrawCategory,
  onImageChange,
}: Props) {
  return (
    <section
      className={styles.formCard}
      aria-labelledby="profile-form-title"
      aria-busy={loading}
    >
      <div className={styles.formHeader}>
        <div>
          <p className={styles.formEyebrow}>Thông tin của bạn</p>
          <h2 id="profile-form-title">
            {profile ? "Chỉnh sửa hồ sơ" : "Tạo hồ sơ nhà cung cấp"}
          </h2>
        </div>
        <span className={styles.requiredNote}>* Bắt buộc</span>
      </div>

      {loading ? (
        <div className={styles.loadingState}>
          <span className={styles.loadingBar} />
          <span className={styles.loadingBar} />
          <span className={styles.loadingBar} />
          <p>Đang tải thông tin hồ sơ...</p>
        </div>
      ) : (
        <form onSubmit={onSubmit} className={styles.formGrid}>
          <div className={styles.field}>
            <label htmlFor="provider-full-name" className={styles.label}>
              Tên nhà cung cấp <span aria-hidden="true">*</span>
            </label>
            <input
              id="provider-full-name"
              type="text"
              required
              maxLength={120}
              value={form.fullName}
              onChange={(event) =>
                setForm({ ...form, fullName: event.target.value })
              }
              className={styles.input}
              placeholder="Tên hiển thị với khách hàng"
            />
          </div>

          <div className={styles.field}>
            <label htmlFor="provider-phone-number" className={styles.label}>
              Số điện thoại liên hệ <span aria-hidden="true">*</span>
            </label>
            <input
              id="provider-phone-number"
              type="tel"
              required
              maxLength={32}
              pattern="(?=(?:\D*\d){8,15}\D*$)[+0-9\(\) .\-]{8,32}"
              title="Nhập 8-15 chữ số; chỉ dùng số, dấu +, khoảng trắng, ngoặc, dấu chấm hoặc dấu gạch ngang."
              value={form.phoneNumber}
              onChange={(event) =>
                setForm({ ...form, phoneNumber: event.target.value })
              }
              className={styles.input}
              aria-describedby="provider-phone-help"
            />
            <span id="provider-phone-help" className={styles.fieldHint}>
              Số đã đăng ký được dùng sẵn nếu hồ sơ cũ chưa có số.
            </span>
          </div>

          <ProviderProfileCategories
            profile={profile}
            categories={categories}
            categoryIds={form.categoryIds}
            additionalCategoryIds={additionalCategoryIds}
            additionalCategories={additionalCategories}
            categoryActionLoading={categoryActionLoading}
            onToggleCategory={onToggleCategory}
            onToggleAdditionalCategory={onToggleAdditionalCategory}
            onRegisterAdditionalCategories={onRegisterAdditionalCategories}
            onWithdrawCategory={onWithdrawCategory}
          />

          <div className={`${styles.field} ${styles.fieldWide}`}>
            <label htmlFor="address" className={styles.label}>
              Khu vực phục vụ <span aria-hidden="true">*</span>
            </label>
            <input
              id="address"
              type="text"
              required
              value={form.address}
              onChange={(event) =>
                setForm({ ...form, address: event.target.value })
              }
              className={styles.input}
              placeholder="Ví dụ: Quận Cầu Giấy, Hà Nội"
              maxLength={500}
            />
          </div>

          <div className={`${styles.field} ${styles.fieldWide}`}>
            <label htmlFor="provider-image-file" className={styles.label}>
              Ảnh đại diện / cơ sở{" "}
              {!form.imageUrl && <span aria-hidden="true">*</span>}
            </label>
            <input
              id="provider-image-file"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              required={!form.imageUrl}
              onChange={(event) =>
                onImageChange(event.currentTarget.files?.[0] ?? null)
              }
              className={styles.input}
              aria-describedby={
                imageError ? "provider-image-error" : "provider-image-help"
              }
              aria-invalid={Boolean(imageError)}
            />
            {imageError && (
              <span
                id="provider-image-error"
                role="alert"
                className={styles.fieldHint}
              >
                {imageError}
              </span>
            )}
            <span id="provider-image-help" className={styles.fieldHint}>
              JPEG, PNG hoặc WebP, tối đa 5 MB.
            </span>
            <ProfileImageComparison
              currentImageUrl={form.imageUrl}
              selectedImageUrl={previewUrl}
            />
          </div>

          <div className={`${styles.field} ${styles.fieldWide}`}>
            <label htmlFor="description" className={styles.label}>
              Giới thiệu kinh nghiệm và dịch vụ{" "}
              <span aria-hidden="true">*</span>
            </label>
            <Textarea
              id="description"
              required
              rows={4}
              value={form.description}
              onChange={(event) =>
                setForm({ ...form, description: event.target.value })
              }
              className={styles.textarea}
              placeholder="Giới thiệu năng lực, kinh nghiệm, cam kết chất lượng..."
              maxLength={1000}
            />
          </div>

          <div className={`${styles.actions} ${styles.fieldWide}`}>
            <Button variant="cancel" type="button" onClick={onCancel}>
              Hủy bỏ
            </Button>
            <Button loading={saving} type="submit" disabled={saving}>
              {saving
                ? "Đang lưu..."
                : profile
                  ? "Lưu và gửi duyệt lại"
                  : "Gửi hồ sơ đăng ký"}
            </Button>
          </div>
        </form>
      )}
    </section>
  );
}
