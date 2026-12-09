"use client";

import styles from "./provider-profile-page.module.css";
import Link from "next/link";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Account,
  ApiRequestError,
  OwnProviderProfile,
  ServiceCategory,
  apiRequest,
  profileImageValidationError,
  uploadProfileImage,
} from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { SafeImage } from "@/shared/ui/safe-image";
import { useToast } from "@/shared/ui/toast";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import {
  AlertTriangle,
  ArrowLeft,
  Briefcase,
  CheckCircle,
  Clock,
  Image as ImageIcon,
  MapPin,
  Phone,
  XCircle,
} from "lucide-react";

type ProfileFormData = {
  fullName: string;
  phoneNumber: string;
  categoryIds: string[];
  address: string;
  imageUrl: string;
  description: string;
};

const emptyFormData: ProfileFormData = {
  fullName: "",
  phoneNumber: "",
  categoryIds: [],
  address: "",
  imageUrl: "",
  description: "",
};

export function ProviderProfilePage() {
  const router = useRouter();
  const toast = useToast();
  const [profile, setProfile] = useState<OwnProviderProfile | null>(null);
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [form, setForm] = useState<ProfileFormData>(emptyFormData);
  const [additionalCategoryIds, setAdditionalCategoryIds] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [categoryActionLoading, setCategoryActionLoading] = useState(false);
  const [error, setError] = useState("");
  const [imageError, setImageError] = useState("");
  const [showConfirm, setShowConfirm] = useState(false);
  const [confirmError, setConfirmError] = useState("");
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();

  const loadData = useCallback(async () => {
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "PROVIDER") {
        router.replace(account.role === "CUSTOMER" ? "/account" : "/admin/providers");
        return;
      }
      const [catList, profileRes] = await Promise.all([
        apiRequest<ServiceCategory[]>("catalog/categories"),
        apiRequest<OwnProviderProfile>("provider/profile").catch((err) => {
          if (err instanceof ApiRequestError && err.status === 404) {
            return null;
          }
          throw err;
        }),
      ]);
      setCategories(catList);
      setProfile(profileRes);
      if (profileRes) {
        setForm({
          fullName: profileRes.fullName,
          phoneNumber: profileRes.phoneNumber?.trim() || account.phoneNumber.trim(),
          categoryIds: profileRes.categoryIds || [],
          address: profileRes.address || "",
          imageUrl: profileRes.imageUrl || "",
          description: profileRes.description || "",
        });
      } else {
        setForm({
          ...emptyFormData,
          fullName: account.fullName,
          phoneNumber: account.phoneNumber,
          categoryIds: catList.length > 0 ? [catList[0].id] : [],
        });
      }
    } catch (cause) {
      if (cause instanceof ApiRequestError && cause.status === 401) {
        router.replace("/login?next=/provider/profile");
        return;
      }
      setError(cause instanceof Error ? cause.message : "Không tải được hồ sơ nhà cung cấp.");
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadData);
  }, [loadData]);

  function toggleCategory(categoryId: string) {
    setForm((prev) => {
      const exists = prev.categoryIds.includes(categoryId);
      const updated = exists
        ? prev.categoryIds.filter((id) => id !== categoryId)
        : [...prev.categoryIds, categoryId];
      return { ...prev, categoryIds: updated };
    });
  }

  function toggleAdditionalCategory(categoryId: string) {
    setError("");
    setAdditionalCategoryIds((current) => current.includes(categoryId)
      ? current.filter((id) => id !== categoryId)
      : [...current, categoryId]);
  }

  async function registerAdditionalCategories() {
    if (additionalCategoryIds.length === 0) {
      setError("Vui lòng chọn ít nhất một danh mục để đăng ký.");
      return;
    }
    setCategoryActionLoading(true);
    setError("");
    try {
      const updated = await apiRequest<OwnProviderProfile>("provider/profile/categories", {
        method: "POST",
        body: JSON.stringify({ categoryIds: additionalCategoryIds }),
      });
      setProfile(updated);
      setAdditionalCategoryIds([]);
      toast.success("Đã gửi yêu cầu đăng ký danh mục mới để Admin duyệt.");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không đăng ký được danh mục.");
    } finally {
      setCategoryActionLoading(false);
    }
  }

  async function withdrawCategory(categoryId: string) {
    setCategoryActionLoading(true);
    setError("");
    try {
      await apiRequest<void>(`provider/profile/categories/${encodeURIComponent(categoryId)}`, {
        method: "DELETE",
      });
      const updated = await apiRequest<OwnProviderProfile>("provider/profile");
      setProfile(updated);
      setForm((current) => ({ ...current, categoryIds: updated.categoryIds }));
      toast.success("Đã rút yêu cầu đăng ký danh mục.");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không rút được yêu cầu danh mục.");
    } finally {
      setCategoryActionLoading(false);
    }
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (!form.fullName.trim()) {
      setError("Vui lòng nhập tên nhà cung cấp.");
      return;
    }
    if (!form.phoneNumber.trim()) {
      setError("Vui lòng nhập số điện thoại liên hệ.");
      return;
    }
    if (form.categoryIds.length === 0) {
      setError("Vui lòng chọn ít nhất một danh mục dịch vụ.");
      return;
    }
    if (!form.address.trim()) {
      setError("Vui lòng nhập địa chỉ hoạt động.");
      return;
    }
    if (!form.imageUrl.trim() && !imageFile) {
      setImageError("Vui lòng chọn ảnh đại diện hoặc cơ sở.");
      return;
    }
    if (!form.description.trim()) {
      setError("Vui lòng nhập mô tả giới thiệu dịch vụ.");
      return;
    }

    if (profile && profile.status === "APPROVED") {
      setConfirmError("");
      setShowConfirm(true);
    } else {
      void saveProfile();
    }
  }

  async function saveProfile(inConfirmationDialog = false) {
    setSaving(true);
    setError("");
    setConfirmError("");
    setImageError("");
    try {
      const imageUrl = imageFile
        ? (await uploadProfileImage("provider/profile/image", imageFile)).imageUrl
        : form.imageUrl;
      const formData = { ...form, imageUrl };
      let updated: OwnProviderProfile;
      if (profile) {
        updated = await apiRequest<OwnProviderProfile>("provider/profile", {
          method: "PUT",
          body: JSON.stringify(formData),
        });
        toast.success("Đã cập nhật hồ sơ. Hồ sơ đã được chuyển về trạng thái chờ duyệt (PENDING).");
      } else {
        updated = await apiRequest<OwnProviderProfile>("provider/applications", {
          method: "POST",
          body: JSON.stringify(formData),
        });
        toast.success("Đã gửi hồ sơ đăng ký nhà cung cấp thành công.");
      }
      setProfile(updated);
      setForm((current) => ({ ...current, imageUrl: updated.imageUrl }));
      selectFile(null);
      setShowConfirm(false);
      setConfirmError("");
    } catch (cause) {
      const message = cause instanceof Error ? cause.message : "Không lưu được hồ sơ.";
      if (inConfirmationDialog) setConfirmError(message);
      else setError(message);
    } finally {
      setSaving(false);
    }
  }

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
            message: "Hồ sơ đang hiển thị với khách hàng và có thể nhận yêu cầu đặt lịch.",
            detail: "",
          }
        : profile.status === "PENDING"
          ? {
              className: styles.noticePending,
              icon: <Clock aria-hidden="true" />,
              label: "Đang xét duyệt",
              title: "Hồ sơ đang chờ Admin duyệt",
              message: "Hồ sơ tạm ẩn khỏi tìm kiếm công khai trong thời gian xét duyệt.",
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

  const selectedCategoryNames = categories
    .filter((category) => form.categoryIds.includes(category.id))
    .map((category) => category.name);
  const additionalCategories = categories.filter((category) => {
    const status = profile?.categories.find((item) => item.id === category.id)?.status;
    return status !== "APPROVED" && status !== "PENDING";
  });

  function categoryStatusLabel(status: OwnProviderProfile["categories"][number]["status"]) {
    switch (status) {
      case "APPROVED": return "Đã duyệt";
      case "PENDING": return "Chờ duyệt";
      case "REJECTED": return "Từ chối";
    }
  }

  return (
    <div className={styles.container}>
      <SiteHeader />
      <main className={styles.wrapper}>
        <header className={styles.pageHeader}>
          <Link href="/provider/packages" className={styles.backLink}>
            <ArrowLeft aria-hidden="true" />
            <span>Về quản lý gói dịch vụ</span>
          </Link>
          <p className={styles.badgeHeader}>Nhà cung cấp dịch vụ</p>
          <h1 className={styles.title}>Hồ sơ nhà cung cấp</h1>
          <p className={styles.subtitle}>
            Cập nhật thông tin giới thiệu, hình ảnh và khu vực hoạt động của bạn.
          </p>
        </header>

        <div className={styles.profileLayout}>
          <aside className={styles.profileAside} aria-labelledby="provider-summary-title">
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

          <div className={styles.profileContent}>
            <section
              className={`${styles.statusNotice} ${statusNotice.className}`}
              role="status"
              aria-live="polite"
            >
              <span className={styles.noticeIcon}>{statusNotice.icon}</span>
              <div className={styles.noticeContent}>
                <span className={styles.noticeLabel}>{statusNotice.label}</span>
                <h2>{statusNotice.title}</h2>
                <p>{statusNotice.message}</p>
                {statusNotice.detail && <p className={styles.noticeDetail}>{statusNotice.detail}</p>}
              </div>
            </section>

            {error && (
              <div className={styles.errorBox} role="alert">
                <AlertTriangle aria-hidden="true" />
                <p>{error}</p>
              </div>
            )}

            {profile?.status === "APPROVED" && (
              <aside className={styles.policyNotice} aria-labelledby="approval-policy-title">
                <AlertTriangle aria-hidden="true" />
                <div>
                  <h2 id="approval-policy-title">Lưu ý khi cập nhật hồ sơ</h2>
                  <p>
                    Theo quy định xét duyệt, lưu thay đổi sẽ chuyển hồ sơ về trạng thái chờ duyệt
                    (PENDING) và tạm ẩn hồ sơ cho đến khi Admin duyệt lại.
                  </p>
                </div>
              </aside>
            )}

            <section className={styles.formCard} aria-labelledby="profile-form-title" aria-busy={loading}>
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
                <form onSubmit={handleSubmit} className={styles.formGrid}>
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
                      onChange={(e) => setForm({ ...form, fullName: e.target.value })}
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
                      pattern="(?=(?:\D*\d){8,15}\D*$)[+0-9() .-]{8,32}"
                      title="Nhập 8-15 chữ số; chỉ dùng số, dấu +, khoảng trắng, ngoặc, dấu chấm hoặc dấu gạch ngang."
                      value={form.phoneNumber}
                      onChange={(e) => setForm({ ...form, phoneNumber: e.target.value })}
                      className={styles.input}
                      aria-describedby="provider-phone-help"
                    />
                    <span id="provider-phone-help" className={styles.fieldHint}>
                      Số đã đăng ký được dùng sẵn nếu hồ sơ cũ chưa có số.
                    </span>
                  </div>

                  <div className={`${styles.field} ${styles.fieldWide}`}>
                    <span className={styles.label} id="provider-category-label">
                      Danh mục dịch vụ cung cấp <span aria-hidden="true">*</span>
                    </span>
                    {profile ? (
                      <ul className={styles.categoryList}>
                        {profile.categories.map((item) => (
                          <li key={item.id} className={styles.categoryRow}>
                            <div>
                              <strong>{categories.find((category) => category.id === item.id)?.name ?? item.id}</strong>
                              <span className={`${styles.categoryStatus} ${item.status === "REJECTED" ? styles.categoryRejected : ""}`}>
                                {categoryStatusLabel(item.status)}
                              </span>
                              {item.status === "REJECTED" && item.rejectionReason && (
                                <p className={styles.categoryReason}>Lý do: {item.rejectionReason}</p>
                              )}
                            </div>
                            {item.status === "PENDING" && (
                              <button
                                type="button"
                                disabled={categoryActionLoading}
                                onClick={() => void withdrawCategory(item.id)}
                                className={styles.withdrawButton}
                              >
                                Rút yêu cầu
                              </button>
                            )}
                          </li>
                        ))}
                      </ul>
                    ) : (
                      <div className={styles.categoryGroup} role="group" aria-labelledby="provider-category-label">
                        {categories.map((cat) => {
                          const selected = form.categoryIds.includes(cat.id);
                          return (
                            <button
                              key={cat.id}
                              type="button"
                              aria-pressed={selected}
                              onClick={() => toggleCategory(cat.id)}
                              className={`${styles.categoryButton} ${
                                selected ? styles.categoryButtonSelected : styles.categoryButtonUnselected
                              }`}
                            >
                              {cat.name}
                            </button>
                          );
                        })}
                      </div>
                    )}
                    {profile?.status === "APPROVED" && (
                      <div className={styles.additionalCategories}>
                        <p className={styles.fieldHint}>Đăng ký thêm danh mục mà bạn muốn cung cấp.</p>
                        {additionalCategories.length ? (
                          <div className={styles.categoryGroup}>
                            {additionalCategories.map((category) => (
                              <label key={category.id} className={styles.additionalCategory}>
                                <input
                                  type="checkbox"
                                  checked={additionalCategoryIds.includes(category.id)}
                                  onChange={() => toggleAdditionalCategory(category.id)}
                                />
                                {category.name}
                              </label>
                            ))}
                          </div>
                        ) : (
                          <p className={styles.fieldHint}>Bạn đã đăng ký tất cả danh mục dịch vụ đang hoạt động.</p>
                        )}
                        {additionalCategories.length > 0 && (
                          <button
                            type="button"
                            disabled={categoryActionLoading}
                            onClick={() => void registerAdditionalCategories()}
                            className={styles.registerCategoryButton}
                          >
                            {categoryActionLoading ? "Đang gửi..." : "Đăng ký thêm"}
                          </button>
                        )}
                      </div>
                    )}
                    {!profile && (
                      <span className={styles.fieldHint}>Chọn ít nhất một danh mục dịch vụ.</span>
                    )}
                  </div>

                  <div className={`${styles.field} ${styles.fieldWide}`}>
                    <label htmlFor="address" className={styles.label}>
                      Khu vực phục vụ <span aria-hidden="true">*</span>
                    </label>
                    <input
                      id="address"
                      type="text"
                      required
                      value={form.address}
                      onChange={(e) => setForm({ ...form, address: e.target.value })}
                      className={styles.input}
                      placeholder="Ví dụ: Quận Cầu Giấy, Hà Nội"
                      maxLength={500}
                    />
                  </div>

                  <div className={`${styles.field} ${styles.fieldWide}`}>
                    <label htmlFor="provider-image-file" className={styles.label}>
                      Ảnh đại diện / cơ sở {!form.imageUrl && <span aria-hidden="true">*</span>}
                    </label>
                    <input
                      id="provider-image-file"
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      required={!form.imageUrl}
                      onChange={(event) => {
                        const selected = event.currentTarget.files?.[0] ?? null;
                        const validationError = profileImageValidationError(selected);
                        if (validationError) {
                          selectFile(null);
                          setImageError(validationError);
                          return;
                        }
                        setImageError("");
                        selectFile(selected);
                      }}
                      className={styles.input}
                      aria-describedby={imageError ? "provider-image-error" : "provider-image-help"}
                      aria-invalid={Boolean(imageError)}
                    />
                    {imageError && (
                      <span id="provider-image-error" role="alert" className={styles.fieldHint}>
                        {imageError}
                      </span>
                    )}
                    <span id="provider-image-help" className={styles.fieldHint}>
                      URL ảnh có thể truy cập công khai; JPEG, PNG hoặc WebP, tối đa 5 MB. Ảnh xem trước nằm bên trái.
                    </span>
                  </div>

                  <div className={`${styles.field} ${styles.fieldWide}`}>
                    <label htmlFor="description" className={styles.label}>
                      Giới thiệu kinh nghiệm và dịch vụ <span aria-hidden="true">*</span>
                    </label>
                    <textarea
                      id="description"
                      required
                      rows={4}
                      value={form.description}
                      onChange={(e) => setForm({ ...form, description: e.target.value })}
                      className={styles.textarea}
                      placeholder="Giới thiệu năng lực, kinh nghiệm, cam kết chất lượng..."
                      maxLength={1000}
                    />
                  </div>

                  <div className={`${styles.actions} ${styles.fieldWide}`}>
                    <button type="button" onClick={() => router.back()} className={styles.cancelBtn}>
                      Hủy bỏ
                    </button>
                    <button type="submit" disabled={saving} className={styles.submitBtn}>
                      {saving
                        ? "Đang lưu..."
                        : profile
                          ? "Lưu và gửi duyệt lại"
                          : "Gửi hồ sơ đăng ký"}
                    </button>
                  </div>
                </form>
              )}
            </section>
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
          <p role="alert" className="mb-4 rounded-md border border-danger/30 bg-danger-bg p-3 text-sm text-danger">
            {confirmError}
          </p>
        )}
      </ConfirmDialog>
    </div>
  );
}
