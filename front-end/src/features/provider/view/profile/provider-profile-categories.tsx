"use client";

import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import type { OwnProviderProfile } from "@/shared/model/profile-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import type { ProfileFormData } from "@/features/provider/model/provider-profile-types";
import styles from "./provider-profile-page.module.css";

type Props = {
  profile: OwnProviderProfile | null;
  categories: ServiceCategory[];
  categoryIds: ProfileFormData["categoryIds"];
  additionalCategoryIds: string[];
  additionalCategories: ServiceCategory[];
  categoryActionLoading: boolean;
  onToggleCategory: (categoryId: string) => void;
  onToggleAdditionalCategory: (categoryId: string) => void;
  onRegisterAdditionalCategories: () => void;
  onWithdrawCategory: (categoryId: string) => void;
};

function categoryStatusLabel(
  status: OwnProviderProfile["categories"][number]["status"],
) {
  switch (status) {
    case "APPROVED":
      return "Đã duyệt";
    case "PENDING":
      return "Chờ duyệt";
    case "REJECTED":
      return "Từ chối";
  }
}

export function ProviderProfileCategories({
  profile,
  categories,
  categoryIds,
  additionalCategoryIds,
  additionalCategories,
  categoryActionLoading,
  onToggleCategory,
  onToggleAdditionalCategory,
  onRegisterAdditionalCategories,
  onWithdrawCategory,
}: Props) {
  return (
    <div className={`${styles.field} ${styles.fieldWide}`}>
      <span className={styles.label} id="provider-category-label">
        Danh mục dịch vụ cung cấp <span aria-hidden="true">*</span>
      </span>
      {profile ? (
        <ul className={styles.categoryList}>
          {profile.categories.map((item) => (
            <li key={item.id} className={styles.categoryRow}>
              <div>
                <strong>
                  {categories.find((category) => category.id === item.id)
                    ?.name ?? item.id}
                </strong>
                <Badge
                  tone={
                    item.status === "APPROVED"
                      ? "success"
                      : item.status === "PENDING"
                        ? "warning"
                        : "danger"
                  }
                >
                  {categoryStatusLabel(item.status)}
                </Badge>
                {item.status === "REJECTED" && item.rejectionReason && (
                  <p className={styles.categoryReason}>
                    Lý do: {item.rejectionReason}
                  </p>
                )}
              </div>
              {item.status === "PENDING" && (
                <Button
                  variant="destructive"
                  type="button"
                  disabled={categoryActionLoading}
                  onClick={() => onWithdrawCategory(item.id)}
                >
                  Rút yêu cầu
                </Button>
              )}
            </li>
          ))}
        </ul>
      ) : (
        <div
          className={styles.categoryGroup}
          role="group"
          aria-labelledby="provider-category-label"
        >
          {categories.map((category) => {
            const selected = categoryIds.includes(category.id);
            return (
              <button
                key={category.id}
                type="button"
                aria-pressed={selected}
                onClick={() => onToggleCategory(category.id)}
                className={`${styles.categoryButton} ${
                  selected
                    ? styles.categoryButtonSelected
                    : styles.categoryButtonUnselected
                }`}
              >
                {category.name}
              </button>
            );
          })}
        </div>
      )}
      {profile?.status === "APPROVED" && (
        <div className={styles.additionalCategories}>
          <p className={styles.fieldHint}>
            Đăng ký thêm danh mục mà bạn muốn cung cấp.
          </p>
          {additionalCategories.length ? (
            <div className={styles.categoryGroup}>
              {additionalCategories.map((category) => (
                <label key={category.id} className={styles.additionalCategory}>
                  <input
                    type="checkbox"
                    checked={additionalCategoryIds.includes(category.id)}
                    onChange={() => onToggleAdditionalCategory(category.id)}
                  />
                  {category.name}
                </label>
              ))}
            </div>
          ) : (
            <p className={styles.fieldHint}>
              Bạn đã đăng ký tất cả danh mục dịch vụ đang hoạt động.
            </p>
          )}
          {additionalCategories.length > 0 && (
            <Button
              type="button"
              disabled={categoryActionLoading}
              onClick={onRegisterAdditionalCategories}
            >
              {categoryActionLoading ? "Đang gửi..." : "Đăng ký thêm"}
            </Button>
          )}
        </div>
      )}
      {!profile && (
        <span className={styles.fieldHint}>
          Chọn ít nhất một danh mục dịch vụ.
        </span>
      )}
    </div>
  );
}
