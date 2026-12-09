"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, ServiceCategory, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import { CategoryIcon, categoryIconOptions } from "@/shared/components/category-icon";
import { errorMessage, requestFieldErrors, requestStatus } from "./admin-request";
import { AdminSearch, matchesAdminSearch } from "./admin-search";

type AdminCategory = ServiceCategory & {
  icon: string;
  displayOrder: number;
  active: boolean;
};

type CategoryForm = {
  id: string;
  name: string;
  description: string;
  icon: string;
  displayOrder: string;
};

const emptyForm: CategoryForm = {
  id: "",
  name: "",
  description: "",
  icon: "sparkles",
  displayOrder: "0",
};

type FieldErrors = Partial<Record<keyof CategoryForm, string>>;

function validate(form: CategoryForm, editing: boolean): FieldErrors {
  const errors: FieldErrors = {};
  if (!editing && !/^[a-z0-9-]{3,40}$/.test(form.id)) {
    errors.id = "Mã danh mục gồm 3–40 ký tự thường a-z, 0-9 hoặc dấu gạch ngang.";
  }
  if (!form.name.trim()) errors.name = "Tên danh mục không được để trống.";
  else if (form.name.trim().length > 80) errors.name = "Tên danh mục tối đa 80 ký tự.";
  if (!form.description.trim()) errors.description = "Mô tả không được để trống.";
  else if (form.description.trim().length > 1000) errors.description = "Mô tả tối đa 1000 ký tự.";
  if (!form.icon.trim()) errors.icon = "Tên icon không được để trống.";
  else if (form.icon.trim().length > 64) errors.icon = "Tên icon tối đa 64 ký tự.";
  const displayOrder = Number(form.displayOrder);
  if (!Number.isInteger(displayOrder) || displayOrder < 0) {
    errors.displayOrder = "Thứ tự hiển thị phải là số nguyên không âm.";
  }
  return errors;
}

export function AdminCategoriesPage() {
  const router = useRouter();
  const [categories, setCategories] = useState<AdminCategory[]>([]);
  const [form, setForm] = useState<CategoryForm>(emptyForm);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [toggleBusy, setToggleBusy] = useState(false);
  const [toggleTarget, setToggleTarget] = useState<AdminCategory | null>(null);
  const [search, setSearch] = useState("");

  const loadCategories = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      setCategories(await apiRequest<AdminCategory[]>("admin/categories"));
    } catch (cause) {
      const status = requestStatus(cause);
      if (status === 401) router.replace("/login?next=/admin/categories");
      setError(status === 403
        ? "Bạn không có quyền quản lý danh mục."
        : errorMessage(cause, "Không tải được danh mục dịch vụ."));
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => { void Promise.resolve().then(loadCategories); }, [loadCategories]);

  const filteredCategories = categories.filter((category) =>
    matchesAdminSearch(search, category.id, category.name, category.description, category.icon, category.displayOrder, category.active ? "đang bật" : "đã tắt"),
  );

  function updateForm<K extends keyof CategoryForm>(field: K, value: CategoryForm[K]) {
    setForm((current) => ({ ...current, [field]: value }));
    setFieldErrors((current) => ({ ...current, [field]: undefined }));
    setError("");
  }

  function startEditing(category: AdminCategory) {
    setEditingId(category.id);
    setForm({
      id: category.id,
      name: category.name,
      description: category.description,
      icon: category.icon,
      displayOrder: String(category.displayOrder),
    });
    setFieldErrors({});
    setError("");
  }

  function resetForm() {
    setEditingId(null);
    setForm(emptyForm);
    setFieldErrors({});
    setError("");
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const errors = validate(form, editingId !== null);
    setFieldErrors(errors);
    setError("");
    if (Object.keys(errors).length) return;

    const body = {
      name: form.name.trim(),
      description: form.description.trim(),
      icon: form.icon.trim(),
      displayOrder: Number(form.displayOrder),
    };
    setSaving(true);
    try {
      if (editingId) {
        await apiRequest<AdminCategory>(`admin/categories/${encodeURIComponent(editingId)}`, {
          method: "PUT",
          body: JSON.stringify(body),
        });
      } else {
        await apiRequest<AdminCategory>("admin/categories", {
          method: "POST",
          body: JSON.stringify({ id: form.id.trim(), ...body }),
        });
      }
      resetForm();
      await loadCategories();
    } catch (cause) {
      const status = requestStatus(cause);
      const apiErrors = requestFieldErrors(cause) as FieldErrors;
      if (Object.keys(apiErrors).length) setFieldErrors(apiErrors);
      else if (status === 409 && !editingId) setFieldErrors({ id: "Mã danh mục đã tồn tại." });
      setError(status === 401
        ? "Phiên đăng nhập đã hết hạn."
        : status === 403
          ? "Bạn không có quyền quản lý danh mục."
          : errorMessage(cause, "Không lưu được danh mục."));
      if (status === 401) router.replace("/login?next=/admin/categories");
    } finally {
      setSaving(false);
    }
  }

  async function setCategoryActive(reason?: string) {
    if (!toggleTarget) return;
    setToggleBusy(true);
    setError("");
    try {
      const updated = await apiRequest<AdminCategory>(
        `admin/categories/${encodeURIComponent(toggleTarget.id)}/active`,
        {
          method: "PATCH",
          body: JSON.stringify({
            active: !toggleTarget.active,
            reason: toggleTarget.active ? reason?.trim() : undefined,
          }),
        },
      );
      setCategories((current) => current.map((category) => category.id === updated.id ? updated : category));
      setToggleTarget(null);
    } catch (cause) {
      const status = requestStatus(cause);
      setError(status === 401
        ? "Phiên đăng nhập đã hết hạn."
        : status === 403
          ? "Bạn không có quyền thay đổi trạng thái danh mục."
          : errorMessage(cause, "Không cập nhật được trạng thái danh mục."));
      if (status === 401) router.replace("/login?next=/admin/categories");
    } finally {
      setToggleBusy(false);
    }
  }

  const inputClass = "min-h-11 w-full rounded-md border border-border bg-surface px-3 text-sm";

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 space-y-6 px-4 py-8 sm:px-6 sm:py-10">
        <header>
          <p className="text-sm font-bold text-brand-600">Quản trị</p>
          <h1 className="mt-2 text-3xl font-bold text-text">Danh mục dịch vụ</h1>
          <p className="mt-2 text-sm text-muted">Tạo, chỉnh sửa và quản lý trạng thái danh mục công khai.</p>
          {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        </header>

        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(20rem,1fr)]">
          <section className="rounded-lg border border-border bg-surface p-4 sm:p-6" aria-labelledby="category-form-title">
            <h2 id="category-form-title" className="text-xl font-bold text-text">
              {editingId ? `Chỉnh sửa danh mục ${editingId}` : "Tạo danh mục"}
            </h2>
            <form className="mt-5 grid gap-4 sm:grid-cols-2" onSubmit={(event) => void submit(event)} noValidate>
              <FormField label="Mã danh mục" htmlFor="category-id" error={fieldErrors.id}>
                <input
                  id="category-id"
                  className={inputClass}
                  value={form.id}
                  disabled={editingId !== null}
                  maxLength={40}
                  pattern="[a-z0-9-]+"
                  onChange={(event) => updateForm("id", event.target.value)}
                  aria-invalid={!!fieldErrors.id}
                  aria-describedby="category-id-help"
                />
                <span id="category-id-help" className="text-xs text-muted">Dùng chữ thường a-z, số 0-9 và dấu gạch ngang.</span>
              </FormField>
              <FormField label="Tên danh mục" htmlFor="category-name" error={fieldErrors.name}>
                <input id="category-name" className={inputClass} value={form.name} maxLength={80} onChange={(event) => updateForm("name", event.target.value)} aria-invalid={!!fieldErrors.name} />
              </FormField>
              <FormField label="Icon" htmlFor="category-icon" error={fieldErrors.icon}>
                <div className="relative">
                  <CategoryIcon
                    icon={form.icon}
                    className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-brand-600"
                    aria-hidden="true"
                  />
                  <select
                    id="category-icon"
                    className={`${inputClass} pl-10`}
                    value={form.icon}
                    onChange={(event) => updateForm("icon", event.target.value)}
                    aria-invalid={!!fieldErrors.icon}
                    aria-describedby={fieldErrors.icon ? "category-icon-error" : undefined}
                  >
                    <option value="" disabled>Chọn icon</option>
                    {form.icon && !categoryIconOptions.some((option) => option.value === form.icon) && (
                      <option value={form.icon}>Icon hiện tại ({form.icon})</option>
                    )}
                    {categoryIconOptions.map(({ value, label }) => (
                      <option key={value} value={value}>{label}</option>
                    ))}
                  </select>
                </div>
              </FormField>
              <FormField label="Thứ tự hiển thị" htmlFor="category-order" error={fieldErrors.displayOrder}>
                <input id="category-order" type="number" min={0} step={1} className={inputClass} value={form.displayOrder} onChange={(event) => updateForm("displayOrder", event.target.value)} aria-invalid={!!fieldErrors.displayOrder} />
              </FormField>
              <div className="sm:col-span-2">
                <FormField label="Mô tả" htmlFor="category-description" error={fieldErrors.description}>
                  <textarea id="category-description" className={`${inputClass} min-h-24 py-2`} value={form.description} maxLength={1000} onChange={(event) => updateForm("description", event.target.value)} aria-invalid={!!fieldErrors.description} />
                </FormField>
              </div>
              <div className="flex flex-wrap gap-3 sm:col-span-2 sm:justify-end">
                {editingId && <Button type="button" variant="secondary" onClick={resetForm}>Hủy sửa</Button>}
                <Button type="submit" loading={saving}>{editingId ? "Lưu thay đổi" : "Tạo danh mục"}</Button>
              </div>
            </form>
          </section>

          <section aria-labelledby="category-list-title" className="min-w-0 lg:sticky lg:top-24 lg:max-h-[calc(100vh-8rem)] lg:overflow-y-auto">
            <h2 id="category-list-title" className="mb-4 text-xl font-bold text-text">Tất cả danh mục</h2>
            <div className="mb-4">
              <AdminSearch id="admin-category-search" label="Tìm danh mục" value={search} onChange={setSearch} />
            </div>
            {loading ? (
              <div className="space-y-3" role="status" aria-label="Đang tải danh mục">
                <Skeleton className="h-24" /><Skeleton className="h-24" />
              </div>
            ) : filteredCategories.length ? (
              <div className="space-y-3">
                {filteredCategories.map((category) => (
                  <article key={category.id} className="flex flex-col gap-3 rounded-lg border border-border bg-surface p-3 sm:flex-row sm:items-center sm:justify-between">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="font-bold text-text">{category.name}</h3>
                        <code className="rounded bg-bg px-2 py-1 text-xs text-muted">{category.id}</code>
                        <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${category.active ? "bg-success-bg text-success" : "bg-danger-bg text-danger"}`}>
                          {category.active ? "Đang bật" : "Đã tắt"}
                        </span>
                      </div>
                      <p className="mt-1 text-sm text-muted">{category.description}</p>
                      <p className="mt-1 text-xs text-muted">Icon: {category.icon} · Thứ tự: {category.displayOrder}</p>
                    </div>
                    <div className="flex shrink-0 gap-2">
                      <Button type="button" variant="secondary" onClick={() => startEditing(category)}>Sửa</Button>
                      <Button type="button" variant={category.active ? "destructive" : "secondary"} onClick={() => setToggleTarget(category)}>
                        {category.active ? "Tắt" : "Bật"}
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
            ) : categories.length ? (
              <EmptyState title="Không tìm thấy danh mục phù hợp" description="Thử từ khóa khác để tìm trong danh sách." />
            ) : <EmptyState title="Chưa có danh mục" description="Tạo danh mục đầu tiên bằng biểu mẫu phía trên." />}
          </section>
        </div>
      </section>
      <ConfirmDialog
        open={toggleTarget !== null}
        title={toggleTarget?.active ? `Tắt danh mục “${toggleTarget.name}”?` : `Bật danh mục “${toggleTarget?.name}”?`}
        description={toggleTarget?.active
          ? "Danh mục sẽ bị ẩn khỏi trang công khai và không thể dùng để tạo gói hoặc đặt lịch mới."
          : "Danh mục sẽ hiển thị trở lại trên trang công khai."}
        confirmLabel={toggleTarget?.active ? "Tắt danh mục" : "Bật danh mục"}
        requireReason={toggleTarget?.active}
        minReasonLength={1}
        loading={toggleBusy}
        onCancel={() => setToggleTarget(null)}
        onConfirm={(reason) => void setCategoryActive(reason)}
      />
    </main>
  );
}
