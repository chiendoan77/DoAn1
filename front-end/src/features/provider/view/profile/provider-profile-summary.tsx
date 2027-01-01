"use client";

import { Briefcase, MapPin, Phone } from "lucide-react";
import { SafeImage } from "@/shared/ui/safe-image";
import type { ProfileFormData } from "@/features/provider/model/provider-profile-types";
import styles from "./provider-profile-page.module.css";

type Props = {
  form: ProfileFormData;
  previewUrl: string | null;
  selectedCategoryNames: string[];
};

export function ProviderProfileSummary({
  form,
  previewUrl,
  selectedCategoryNames,
}: Props) {
  return (
    <aside
      className={styles.profileAside}
      aria-labelledby="provider-summary-title"
    >
      <div className={styles.imageFrame}>
        <SafeImage
          src={previewUrl ?? form.imageUrl}
          alt="Ảnh hồ sơ nhà cung cấp"
          className={styles.profileImage}
        />
        <span className={styles.imageLabel}>Ảnh hồ sơ</span>
      </div>
      <div className={styles.profileSummary}>
        <p className={styles.summaryEyebrow}>Hồ sơ hiển thị</p>
        <h2 id="provider-summary-title" className={styles.profileName}>
          {form.fullName || "Tên nhà cung cấp"}
        </h2>
        <p className={styles.profileIntro}>
          Thông tin xem trước sẽ cập nhật khi bạn chỉnh sửa biểu mẫu.
        </p>
        <div className={styles.profileFacts}>
          <div className={styles.profileFact}>
            <Phone aria-hidden="true" />
            <div>
              <span>Số liên hệ</span>
              <strong>{form.phoneNumber || "Chưa có số điện thoại"}</strong>
            </div>
          </div>
          <div className={styles.profileFact}>
            <MapPin aria-hidden="true" />
            <div>
              <span>Khu vực hoạt động</span>
              <strong>{form.address || "Chưa cập nhật địa chỉ"}</strong>
            </div>
          </div>
          <div className={styles.profileFact}>
            <Briefcase aria-hidden="true" />
            <div>
              <span>Dịch vụ</span>
              <strong>
                {selectedCategoryNames.length > 0
                  ? selectedCategoryNames.join(", ")
                  : "Chưa chọn danh mục"}
              </strong>
            </div>
          </div>
        </div>
      </div>
    </aside>
  );
}
