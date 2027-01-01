import { FormEvent, useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import {
  errorMessage,
  requestFieldErrors,
  requestStatus,
} from "../model/admin-request";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import {
  type AdminCategory,
  type CategoryForm,
  type FieldErrors,
  emptyForm,
  validate,
  listCategories,
  saveCategory,
  toggleCategory,
} from "../model/categories";

export function useAdminCategoriesViewModel() {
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
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      setCategories(await listCategories());
    } catch (cause) {
      const status = requestStatus(cause);
      if (status === 401) router.replace("/login?next=/admin/categories");
      setError(
        status === 403
          ? "Bạn không có quyền quản lý danh mục."
          : errorMessage(cause, "Không tải được danh mục dịch vụ."),
      );
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadCategories);
  }, [loadCategories]);

  const filteredCategories = categories.filter((category) =>
    matchesAdminSearch(
      search,
      category.id,
      category.name,
      category.description,
      category.icon,
      category.displayOrder,
      category.active ? "đang bật" : "đã tắt",
    ),
  );

  function updateForm<K extends keyof CategoryForm>(
    field: K,
    value: CategoryForm[K],
  ) {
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

    setSaving(true);
    try {
      await saveCategory(form, editingId);
      resetForm();
      await loadCategories();
    } catch (cause) {
      const status = requestStatus(cause);
      const apiErrors = requestFieldErrors(cause) as FieldErrors;
      if (Object.keys(apiErrors).length) setFieldErrors(apiErrors);
      else if (status === 409 && !editingId)
        setFieldErrors({ id: "Mã danh mục đã tồn tại." });
      setError(
        status === 401
          ? "Phiên đăng nhập đã hết hạn."
          : status === 403
            ? "Bạn không có quyền quản lý danh mục."
            : errorMessage(cause, "Không lưu được danh mục."),
      );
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
      const updated = await toggleCategory(toggleTarget, reason);
      setCategories((current) =>
        current.map((category) =>
          category.id === updated.id ? updated : category,
        ),
      );
      setToggleTarget(null);
    } catch (cause) {
      const status = requestStatus(cause);
      setError(
        status === 401
          ? "Phiên đăng nhập đã hết hạn."
          : status === 403
            ? "Bạn không có quyền thay đổi trạng thái danh mục."
            : errorMessage(cause, "Không cập nhật được trạng thái danh mục."),
      );
      if (status === 401) router.replace("/login?next=/admin/categories");
    } finally {
      setToggleBusy(false);
    }
  }

  return {
    categories,
    form,
    editingId,
    fieldErrors,
    error,
    loading,
    saving,
    toggleBusy,
    toggleTarget,
    setToggleTarget,
    search,
    setSearch,
    filteredCategories,
    updateForm,
    startEditing,
    resetForm,
    submit,
    setCategoryActive,
  };
}
