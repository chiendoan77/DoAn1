"use client";

import styles from "./provider-profile-page.module.css";
import Link from "next/link";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, ApiRequestError, OwnProviderProfile, ServiceCategory, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { SafeImage } from "@/shared/ui/safe-image";
import { useToast } from "@/shared/ui/toast";
import { ArrowLeft, AlertTriangle, CheckCircle, Clock, XCircle } from "lucide-react";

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
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [showConfirm, setShowConfirm] = useState(false);

  const loadData = useCallback(async () => {
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "PROVIDER") {
        router.replace(account.role === "CUSTOMER" ? "/account" : "/admin/providers");
        return;
      }
      const [catList, profileRes] = await Promise.all([
        apiRequest<ServiceCategory[]>("services/categories"),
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
    if (!form.imageUrl.trim()) {
      setError("Vui lòng nhập URL ảnh đại diện hoặc cơ sở.");
      return;
    }
    if (!form.description.trim()) {
      setError("Vui lòng nhập mô tả giới thiệu dịch vụ.");
      return;
    }

    if (profile && profile.status === "APPROVED") {
      setShowConfirm(true);
    } else {
      void saveProfile();
    }
  }

  async function saveProfile() {
    setSaving(true);
    setError("");
    try {
      let updated: OwnProviderProfile;
      if (profile) {
        updated = await apiRequest<OwnProviderProfile>("provider/profile", {
          method: "PUT",
          body: JSON.stringify(form),
        });
        toast.success("Đã cập nhật hồ sơ. Hồ sơ đã được chuyển về trạng thái chờ duyệt (PENDING).");
      } else {
        updated = await apiRequest<OwnProviderProfile>("provider/applications", {
          method: "POST",
          body: JSON.stringify(form),
        });
        toast.success("Đã gửi hồ sơ đăng ký nhà cung cấp thành công.");
      }
      setProfile(updated);
      setShowConfirm(false);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không lưu được hồ sơ.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className={styles.container}>
      <SiteHeader />
      <main className={styles.wrapper}>
        <Link href="/provider/packages" className={styles.backLink}>
          <ArrowLeft className="h-4 w-4" />
          <span>Về quản lý gói dịch vụ</span>
        </Link>

        <p className={styles.badgeHeader}>Nhà cung cấp dịch vụ</p>
        <h1 className={styles.title}>Hồ sơ nhà cung cấp</h1>
        <p className={styles.subtitle}>
          Quản lý thông tin giới thiệu, danh mục hoạt động và trạng thái phê duyệt của bạn.
        </p>

        {error && <div className={styles.errorBox}>{error}</div>}

        {profile && (
          <>
            {profile.status === "REJECTED" && (
              <div className={styles.rejectedBox}>
                <div className="flex items-start gap-3">
                  <XCircle className="mt-0.5 h-5 w-5 shrink-0 text-[#b91c1c]" />
                  <div>
                    <h2 className="font-semibold text-[#b91c1c]">Hồ sơ đã bị từ chối phê duyệt</h2>
                    <p className="mt-1">
                      {profile.rejectionReason
                        ? `Lý do từ chối từ Quản trị viên: "${profile.rejectionReason}"`
                        : "Quản trị viên chưa cung cấp lý do cụ thể. Vui lòng kiểm tra lại thông tin và cập nhật hồ sơ."}
                    </p>
                    <p className="mt-1 text-xs opacity-80">
                      Hãy chỉnh sửa lại các thông tin chưa phù hợp bên dưới và nhấn &quot;Lưu và gửi duyệt lại&quot;.
                    </p>
                  </div>
                </div>
              </div>
            )}

            {profile.status === "PENDING" && (
              <div className={styles.pendingBox}>
                <div className="flex items-start gap-3">
                  <Clock className="mt-0.5 h-5 w-5 shrink-0 text-[#1e40af]" />
                  <div>
                    <h2 className="font-semibold text-[#1e40af]">Hồ sơ đang chờ duyệt (PENDING)</h2>
                    <p className="mt-1">
                      Hồ sơ của bạn đã được gửi tới Ban quản trị. Trong thời gian chờ xét duyệt, hồ sơ tạm ẩn khỏi danh sách tìm kiếm công khai.
                    </p>
                  </div>
                </div>
              </div>
            )}

            {profile.status === "APPROVED" && (
              <div className={styles.approvedBox}>
                <div className="flex items-start gap-3">
                  <CheckCircle className="mt-0.5 h-5 w-5 shrink-0 text-[#166534]" />
                  <div>
                    <h2 className="font-semibold text-[#166534]">Hồ sơ đã được phê duyệt (APPROVED)</h2>
                    <p className="mt-1">
                      Hồ sơ của bạn đang hoạt động bình thường trên hệ thống và hiển thị cho khách hàng đặt lịch.
                    </p>
                  </div>
                </div>
              </div>
            )}
          </>
        )}

        <div className={styles.warningBox}>
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-[#9a3412]" />
            <div>
              <h2 className="font-semibold text-[#9a3412]">Quy định xét duyệt hồ sơ (DEC-009)</h2>
              <p className="mt-1 text-xs sm:text-sm">
                Mỗi khi bạn thực hiện cập nhật thông tin hồ sơ, hệ thống sẽ tự động chuyển trạng thái về <strong>Đang chờ duyệt (PENDING)</strong>. Toàn bộ hồ sơ sẽ tạm thời ẩn khỏi tìm kiếm công khai cho đến khi Quản trị viên duyệt lại.
              </p>
            </div>
          </div>
        </div>

        <section className={styles.card}>
          <h2 className={styles.cardTitle}>
            {profile ? "Chỉnh sửa thông tin hồ sơ" : "Tạo hồ sơ nhà cung cấp"}
          </h2>

          {loading ? (
            <p className="mt-6 text-sm text-[#6c7971]">Đang tải thông tin hồ sơ...</p>
          ) : (
            <form onSubmit={handleSubmit} className={styles.formGrid}>
              <div>
                <label htmlFor="provider-full-name" className={styles.label}>
                  Tên nhà cung cấp <span className="text-red-500">*</span>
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

              <div>
                <label htmlFor="provider-phone-number" className={styles.label}>
                  Số điện thoại liên hệ <span className="text-red-500">*</span>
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
                />
                <span className="mt-1 block text-xs text-[#719071]">
                  Thay đổi tên hoặc số điện thoại sẽ gửi lại toàn bộ hồ sơ để Admin duyệt.
                </span>
              </div>

              <div>
                <label className={styles.label}>
                  Danh mục dịch vụ cung cấp <span className="text-red-500">*</span>
                </label>
                <div className={styles.categoryGroup}>
                  {categories.map((cat) => {
                    const selected = form.categoryIds.includes(cat.id);
                    return (
                      <button
                        key={cat.id}
                        type="button"
                        onClick={() => toggleCategory(cat.id)}
                        className={`${styles.categoryButton} ${
                          selected
                            ? styles.categoryButtonSelected
                            : styles.categoryButtonUnselected
                        }`}
                      >
                        {selected ? "✓ " : "+ "}
                        {cat.name}
                      </button>
                    );
                  })}
                </div>
                <span className="mt-1 block text-xs text-[#719071]">
                  Nhấp để chọn hoặc bỏ chọn danh mục bạn có thể phục vụ.
                </span>
              </div>

              <div>
                <label htmlFor="address" className={styles.label}>
                  Địa chỉ hoạt động / Khu vực phục vụ <span className="text-red-500">*</span>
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

              <div>
                <label htmlFor="imageUrl" className={styles.label}>
                  URL hình ảnh đại diện / cơ sở <span className="text-red-500">*</span>
                </label>
                <input
                  id="imageUrl"
                  type="url"
                  required
                  value={form.imageUrl}
                  onChange={(e) => setForm({ ...form, imageUrl: e.target.value })}
                  className={styles.input}
                  placeholder="https://example.com/avatar.jpg"
                  maxLength={2048}
                />
                {form.imageUrl && (
                  <div className="mt-3 flex items-center gap-3">
                    <div className="h-16 w-16 overflow-hidden rounded-2xl border border-[#dce5dc]">
                      <SafeImage
                        src={form.imageUrl}
                        alt="Preview"
                        className="h-full w-full"
                      />
                    </div>
                    <span className="text-xs text-[#6c7971]">Xem trước hình ảnh đại diện</span>
                  </div>
                )}
              </div>

              <div>
                <label htmlFor="description" className={styles.label}>
                  Mô tả giới thiệu kinh nghiệm & dịch vụ <span className="text-red-500">*</span>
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

              <div className={styles.actions}>
                <button
                  type="submit"
                  disabled={saving}
                  className={styles.submitBtn}
                >
                  {saving
                    ? "Đang lưu..."
                    : profile
                    ? "Lưu và gửi duyệt lại"
                    : "Gửi hồ sơ đăng ký"}
                </button>
                <button
                  type="button"
                  onClick={() => router.back()}
                  className={styles.cancelBtn}
                >
                  Hủy bỏ
                </button>
              </div>
            </form>
          )}
        </section>
      </main>

      <ConfirmDialog
        open={showConfirm}
        title="Xác nhận cập nhật hồ sơ"
        description="Hồ sơ của bạn hiện đang ở trạng thái ĐÃ DUYỆT (APPROVED). Theo quy định DEC-009, khi cập nhật thông tin, hồ sơ sẽ chuyển về trạng thái CHỜ DUYỆT (PENDING) và tạm thời không hiển thị công khai. Bạn có chắc chắn muốn tiếp tục?"
        confirmLabel="Đồng ý cập nhật"
        cancelLabel="Xem lại"
        loading={saving}
        onConfirm={() => void saveProfile()}
        onCancel={() => setShowConfirm(false)}
      />
    </div>
  );
}
