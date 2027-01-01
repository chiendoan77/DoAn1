import type { ServiceCategory } from "@/shared/model/catalog-types";
import { apiRequest } from "@/lib/client/api";

export type AdminCategory = ServiceCategory & {
  icon: string;
  displayOrder: number;
  active: boolean;
};

export type CategoryForm = {
  id: string;
  name: string;
  description: string;
  icon: string;
  displayOrder: string;
};

export const emptyForm: CategoryForm = {
  id: "",
  name: "",
  description: "",
  icon: "sparkles",
  displayOrder: "0",
};

export type FieldErrors = Partial<Record<keyof CategoryForm, string>>;

export function validate(form: CategoryForm, editing: boolean): FieldErrors {
  const errors: FieldErrors = {};
  if (!editing && !/^[a-z0-9-]{3,40}$/.test(form.id)) {
    errors.id =
      "Mã danh mục gồm 3–40 ký tự thường a-z, 0-9 hoặc dấu gạch ngang.";
  }
  if (!form.name.trim()) errors.name = "Tên danh mục không được để trống.";
  else if (form.name.trim().length > 80)
    errors.name = "Tên danh mục tối đa 80 ký tự.";
  if (!form.description.trim())
    errors.description = "Mô tả không được để trống.";
  else if (form.description.trim().length > 1000)
    errors.description = "Mô tả tối đa 1000 ký tự.";
  if (!form.icon.trim()) errors.icon = "Tên icon không được để trống.";
  else if (form.icon.trim().length > 64)
    errors.icon = "Tên icon tối đa 64 ký tự.";
  const displayOrder = Number(form.displayOrder);
  if (!Number.isInteger(displayOrder) || displayOrder < 0) {
    errors.displayOrder = "Thứ tự hiển thị phải là số nguyên không âm.";
  }
  return errors;
}

export function listCategories() {
  return apiRequest<AdminCategory[]>("admin/categories");
}

export async function saveCategory(
  form: CategoryForm,
  editingId: string | null,
) {
  const body = {
    name: form.name.trim(),
    description: form.description.trim(),
    icon: form.icon.trim(),
    displayOrder: Number(form.displayOrder),
  };
  if (editingId) {
    await apiRequest<AdminCategory>(
      `admin/categories/${encodeURIComponent(editingId)}`,
      {
        method: "PUT",
        body: JSON.stringify(body),
      },
    );
  } else {
    await apiRequest<AdminCategory>("admin/categories", {
      method: "POST",
      body: JSON.stringify({ id: form.id.trim(), ...body }),
    });
  }
}

export function toggleCategory(toggleTarget: AdminCategory, reason?: string) {
  return apiRequest<AdminCategory>(
    `admin/categories/${encodeURIComponent(toggleTarget.id)}/active`,
    {
      method: "PATCH",
      body: JSON.stringify({
        active: !toggleTarget.active,
        reason: toggleTarget.active ? reason?.trim() : undefined,
      }),
    },
  );
}
