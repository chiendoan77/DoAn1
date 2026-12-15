"use client";


import styles from "./provider-packages-page.module.css";
import Link from "next/link";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, ApiRequestError, OwnProviderProfile, PageResult, ServiceCategory, ServicePackage, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useToast } from "@/shared/ui/toast";
import { ArrowLeft } from "lucide-react";

type PackageForm = {
  categoryId: string;
  name: string;
  description: string;
  price: string;
  durationMinutes: string;
};

const emptyForm: PackageForm = {
  categoryId: "",
  name: "",
  description: "",
  price: "",
  durationMinutes: "",
};

const statusLabels: Record<ServicePackage["status"], string> = {
  DRAFT: "Bản nháp",
  PENDING_APPROVAL: "Đang chờ duyệt",
  APPROVED: "Đã duyệt",
  REJECTED: "Bị từ chối",
  INACTIVE: "Đã ngừng hoạt động",
};

export function ProviderPackagesPage() {
  const router = useRouter();
  const toast = useToast();
  const [categories, setCategories] = useState<ServiceCategory[]>([]);
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [providerProfile, setProviderProfile] = useState<OwnProviderProfile | null>(null);
  const [accountPhone, setAccountPhone] = useState("");
  const [editing, setEditing] = useState<ServicePackage | null>(null);
  const [form, setForm] = useState<PackageForm>(emptyForm);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [archivePackage, setArchivePackage] = useState<ServicePackage | null>(null);
  const [archiving, setArchiving] = useState(false);

  const load = useCallback(async () => {
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "PROVIDER") {
        router.replace(account.role === "CUSTOMER" ? "/account" : "/admin/providers");
        return;
      }
      setAccountPhone(account.phoneNumber);
      const [categoryList, result, profile] = await Promise.all([
        apiRequest<ServiceCategory[]>("catalog/categories"),
        apiRequest<PageResult<ServicePackage>>("provider/packages/my?page=0&size=100"),
        apiRequest<OwnProviderProfile>("provider/profile").catch((cause) => {
          if (cause instanceof ApiRequestError && cause.status === 404) {
            return null;
          }
          throw cause;
        }),
      ]);
      setCategories(categoryList);
      setPackages(result.content);
      setProviderProfile(profile);
      setForm((current) => current.categoryId || !categoryList.length
        ? current
        : { ...current, categoryId: categoryList[0].id });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được gói dịch vụ.");
      if (cause instanceof ApiRequestError && cause.status === 401) {
        router.replace("/login?next=/provider-dashboard/packages");
      }
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => { void Promise.resolve().then(load); }, [load]);

  const providerPhone = providerProfile?.phoneNumber?.trim() || accountPhone.trim();

  function startEdit(servicePackage: ServicePackage) {
    setEditing(servicePackage);
    setForm({
      categoryId: servicePackage.categoryId,
      name: servicePackage.name,
      description: servicePackage.description,
      price: String(servicePackage.price),
      durationMinutes: String(servicePackage.durationMinutes),
    });
  }

  function resetForm() {
    setEditing(null);
    setForm({ ...emptyForm, categoryId: categories[0]?.id ?? "" });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (!providerProfile || !providerPhone) {
      setError("Không tìm thấy số điện thoại trong hồ sơ hoặc tài khoản nhà cung cấp.");
      return;
    }
    if ((!editing || editing.status === "APPROVED") && providerProfile.status !== "APPROVED") {
      setError("Hồ sơ nhà cung cấp cần được Admin duyệt trước khi tạo hoặc cập nhật gói.");
      return;
    }
    setSaving(true);
    const body = JSON.stringify({
      ...form,
      providerPhone,
      price: Number(form.price),
      durationMinutes: Number(form.durationMinutes),
      ...(editing ? { expectedVersion: editing.version } : {}),
    });
    try {
      await apiRequest<ServicePackage>(editing ? `provider/packages/${editing.id}` : "provider/packages", {
        method: editing ? "PUT" : "POST",
        body,
      });
      resetForm();
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không lưu được gói dịch vụ.");
    } finally {
      setSaving(false);
    }
  }

  async function submitForApproval(servicePackage: ServicePackage) {
    setError("");
    try {
      await apiRequest<ServicePackage>(`provider/packages/${servicePackage.id}/submit`, {
        method: "POST",
        body: JSON.stringify({ expectedVersion: servicePackage.version }),
      });
      toast.success("Đã gửi gói để Admin duyệt.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không gửi duyệt được gói dịch vụ.");
    }
  }

  async function archive(servicePackage: ServicePackage) {
    setArchiving(true);
    setError("");
    try {
      await apiRequest<void>(`provider/packages/${servicePackage.id}?expectedVersion=${servicePackage.version}`, { method: "DELETE" });
      toast.success("Đã ngừng hoạt động gói.");
      setArchivePackage(null);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không ngừng hoạt động được gói dịch vụ.");
    } finally {
      setArchiving(false);
    }
  }

  return (
    <main id="main-content" className={styles.style1}>
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className={styles.style2}>
        <Link className={styles.style3} href="/history"><ArrowLeft className="mr-1 inline h-4 w-4" /> Quay lại tài khoản</Link>
        <p className={styles.style4}>Catalog</p>
        <h1 className={styles.style5}>Gói dịch vụ của tôi</h1>
        <p className={styles.style6}>Gói mới và mọi thay đổi nội dung cần được Admin duyệt trước khi công khai.</p>
        {error && <p role="alert" className={styles.style7}>{error}</p>}
        {!loading && (!providerProfile || providerProfile.status !== "APPROVED") && (
          <p role="status" className={styles.style7}>
            {providerProfile
              ? "Hồ sơ nhà cung cấp đang chờ Admin duyệt. Số điện thoại hiển thị trên gói sẽ lấy từ hồ sơ đã được duyệt."
              : "Bạn chưa có hồ sơ nhà cung cấp hoặc hồ sơ chưa có số điện thoại. Hãy hoàn tất hồ sơ trước khi tạo gói."}{" "}
            <Link href="/provider-dashboard/profile">Mở hồ sơ</Link>
          </p>
        )}

        <div className={styles.workspace}>
          <section className={styles.style8}>
            <h2 className={styles.style9}>{editing ? "Cập nhật gói" : "Tạo gói mới"}</h2>
            <form className={styles.style10} onSubmit={(event) => void save(event)}>
            <label className={styles.style11}>
              Danh mục
              <select required value={form.categoryId} onChange={(event) => setForm({ ...form, categoryId: event.target.value })} className={styles.style12}>
                {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
              </select>
            </label>
            <label className={styles.style11}>
              Tên gói
              <input required maxLength={120} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} className={styles.style12} />
            </label>
            <label className={styles.style11}>
              Giá cố định (VND)
              <input required min="1" max={9999999999} step="1" type="number" value={form.price} onChange={(event) => setForm({ ...form, price: event.target.value })} className={styles.style12} />
            </label>
            <label className={styles.style11}>
              Thời lượng (phút)
              <input required min="1" max={1440} step="1" type="number" value={form.durationMinutes} onChange={(event) => setForm({ ...form, durationMinutes: event.target.value })} className={styles.style12} />
            </label>
            <label className={styles.style13}>
              Số điện thoại hiển thị trên gói
              <input
                type="tel"
                readOnly
                aria-label="Số điện thoại hiển thị trên gói"
                aria-describedby="provider-phone-hint"
                value={providerPhone}
                className={styles.style12}
              />
              <span id="provider-phone-hint" className={styles.style6}>
                Ưu tiên số trong hồ sơ; nếu hồ sơ chưa có thì dùng số điện thoại đã đăng ký. Muốn đổi số liên hệ, cập nhật tại{" "}
                <Link href="/provider-dashboard/profile">hồ sơ nhà cung cấp</Link>.
              </span>
            </label>
            <label className={styles.style13}>
              Mô tả
              <textarea required maxLength={1000} rows={4} value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} className={styles.style14} />
            </label>
            <div className={styles.style15}>
              <button
                disabled={
                  saving ||
                  categories.length === 0 ||
                  !providerProfile ||
                  !providerPhone ||
                  ((!editing || editing.status === "APPROVED") && providerProfile.status !== "APPROVED")
                }
                className={styles.style16}
              >
                {saving ? "Đang lưu…" : editing ? "Lưu thay đổi" : "Tạo bản nháp"}
              </button>
              {editing && <button type="button" onClick={resetForm} className={styles.style17}>Hủy sửa</button>}
            </div>
            </form>
          </section>

          <section className={styles.style18} aria-labelledby="provider-package-list-title">
            <h2 id="provider-package-list-title" className={styles.style19}>Danh sách gói</h2>
            {loading ? <p className={styles.style20}>Đang tải…</p> : packages.length === 0 ? (
              <p className={styles.style21}>Bạn chưa tạo gói dịch vụ nào.</p>
            ) : (
              <div className={styles.style22}>
                {packages.map((servicePackage) => (
                  <article key={servicePackage.id} className={styles.style23}>
                    <div className={styles.style24}>
                      <div>
                        <p className={styles.style25}>{categories.find((category) => category.id === servicePackage.categoryId)?.name ?? servicePackage.categoryId}</p>
                        <h3 className={styles.style26}>{servicePackage.name}</h3>
                      </div>
                      <span className={styles.style27}>{statusLabels[servicePackage.status]}</span>
                    </div>
                    <p className={styles.style6}>{servicePackage.description}</p>
                    <p className={styles.style28}>{new Intl.NumberFormat("vi-VN").format(servicePackage.price)} ₫ · {servicePackage.durationMinutes} phút</p>
                    {servicePackage.status === "REJECTED" && servicePackage.rejectionReason && <p className={styles.style29}>Lý do từ chối: {servicePackage.rejectionReason}</p>}
                    <div className={styles.style30}>
                      {servicePackage.status !== "PENDING_APPROVAL" && servicePackage.status !== "INACTIVE" && (
                        <button type="button" onClick={() => startEdit(servicePackage)} className={styles.style31}>Chỉnh sửa</button>
                      )}
                      {(servicePackage.status === "DRAFT" || servicePackage.status === "REJECTED") && (
                        <button type="button" onClick={() => void submitForApproval(servicePackage)} className={styles.style32}>Gửi duyệt</button>
                      )}
                      {servicePackage.status !== "INACTIVE" && (
                        <button type="button" onClick={() => setArchivePackage(servicePackage)} className={styles.style33}>Ngừng hoạt động</button>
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
        open={archivePackage !== null}
        title={archivePackage ? `Ngừng hoạt động "${archivePackage.name}"?` : "Ngừng hoạt động gói?"}
        description="Gói sẽ ngừng hiển thị với khách hàng. Các lịch hẹn đã tạo không bị ảnh hưởng."
        confirmLabel="Ngừng hoạt động"
        requireText={archivePackage?.name}
        loading={archiving}
        onCancel={() => setArchivePackage(null)}
        onConfirm={() => archivePackage ? void archive(archivePackage) : undefined}
      />
    </main>
  );
}
