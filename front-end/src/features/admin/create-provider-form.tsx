"use client";

import { FormEvent, useState } from "react";
import {
  AdminAccount,
  ServiceCategory,
  apiRequest,
  profileImageValidationError,
  uploadProfileImage,
} from "@/lib/api";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { SafeImage } from "@/shared/ui/safe-image";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import { errorMessage, requestFieldErrors, requestStatus } from "./admin-request";

type ProviderForm = {
  identityAccountId: string;
  fullName: string;
  categoryIds: string[];
  address: string;
  description: string;
};

const emptyForm: ProviderForm = {
  identityAccountId: "",
  fullName: "",
  categoryIds: [],
  address: "",
  description: "",
};

type Props = {
  accounts: AdminAccount[];
  categories: ServiceCategory[];
  onCreated: () => void;
  onUnauthorized: () => void;
  onForbidden: () => void;
};

function validate(form: ProviderForm, imageFile: File | null): Partial<Record<keyof ProviderForm | "imageFile", string>> {
  const errors: Partial<Record<keyof ProviderForm | "imageFile", string>> = {};
  if (!form.identityAccountId) errors.identityAccountId = "Hãy chọn tài khoản nhà cung cấp.";
  if (!form.fullName.trim()) errors.fullName = "Tên nhà cung cấp không được để trống.";
  else if (form.fullName.trim().length > 120) errors.fullName = "Tên tối đa 120 ký tự.";
  if (!form.categoryIds.length) errors.categoryIds = "Chọn ít nhất một danh mục.";
  if (!form.address.trim()) errors.address = "Địa chỉ không được để trống.";
  else if (form.address.trim().length > 500) errors.address = "Địa chỉ tối đa 500 ký tự.";
  if (!imageFile) errors.imageFile = "Hãy chọn ảnh hồ sơ nhà cung cấp.";
  else {
    const imageError = profileImageValidationError(imageFile);
    if (imageError) errors.imageFile = imageError;
  }
  if (!form.description.trim()) errors.description = "Mô tả không được để trống.";
  else if (form.description.trim().length > 1000) errors.description = "Mô tả tối đa 1000 ký tự.";
  return errors;
}

const apiFieldNames: Record<string, keyof ProviderForm | "imageFile"> = {
  identityAccountId: "identityAccountId",
  fullName: "fullName",
  categoryIds: "categoryIds",
  address: "address",
  imageUrl: "imageFile",
  description: "description",
};

export function AdminCreateProviderForm({ accounts, categories, onCreated, onUnauthorized, onForbidden }: Props) {
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState<Partial<Record<keyof ProviderForm | "imageFile", string>>>({});
  const [formError, setFormError] = useState("");
  const [busy, setBusy] = useState(false);
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();

  function update<K extends keyof ProviderForm>(key: K, value: ProviderForm[K]) {
    setForm((current) => ({ ...current, [key]: value }));
    setErrors((current) => ({ ...current, [key]: undefined }));
    setFormError("");
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const validationErrors = validate(form, imageFile);
    setErrors(validationErrors);
    setFormError("");
    if (Object.keys(validationErrors).length) return;
    if (!imageFile) return;

    setBusy(true);
    try {
      const uploadedImage = await uploadProfileImage(
        `admin/providers/${encodeURIComponent(form.identityAccountId)}/image`,
        imageFile,
      );
      await apiRequest("admin/providers", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          fullName: form.fullName.trim(),
          address: form.address.trim(),
          imageUrl: uploadedImage.imageUrl,
          description: form.description.trim(),
        }),
      });
      setForm(emptyForm);
      selectFile(null);
      onCreated();
    } catch (cause) {
      const status = requestStatus(cause);
      if (status === 401) onUnauthorized();
      else if (status === 403) onForbidden();
      const fieldErrors = Object.fromEntries(Object.entries(requestFieldErrors(cause))
        .flatMap(([field, message]) => apiFieldNames[field] ? [[apiFieldNames[field], message]] : []));
      if (Object.keys(fieldErrors).length) setErrors(fieldErrors);
      setFormError(errorMessage(cause, "Không tạo được hồ sơ nhà cung cấp."));
    } finally {
      setBusy(false);
    }
  }

  const inputClass = "min-h-11 w-full rounded-md border border-border bg-surface px-3 text-sm";

  return (
    <section className="rounded-lg border border-border bg-surface p-4 sm:p-6">
      <h2 className="text-xl font-bold text-text">Tạo hồ sơ nhà cung cấp</h2>
      <p className="mt-1 text-sm text-muted">Hồ sơ được tạo ở trạng thái đã duyệt và gắn với tài khoản đang hoạt động.</p>
      {formError && <p role="alert" className="mt-4 rounded-md bg-danger-bg p-3 text-sm text-danger">{formError}</p>}
      <form className="mt-5 grid gap-4 sm:grid-cols-2" onSubmit={(event) => void submit(event)} noValidate>
        <FormField label="Tài khoản nhà cung cấp" htmlFor="provider-account" error={errors.identityAccountId}>
          <select
            id="provider-account"
            className={inputClass}
            value={form.identityAccountId}
            onChange={(event) => {
              update("identityAccountId", event.target.value);
              selectFile(null);
              setErrors((current) => ({ ...current, imageFile: undefined }));
            }}
            aria-invalid={!!errors.identityAccountId}
          >
            <option value="">Chọn tài khoản</option>
            {accounts.map((account) => <option key={account.id} value={account.id}>{account.fullName} · {account.email || account.phoneNumber}</option>)}
          </select>
          {!accounts.length && <p className="mt-1 text-xs text-muted">Không có tài khoản nhà cung cấp đang hoạt động trong danh sách hiện tải.</p>}
        </FormField>
        <FormField label="Tên hiển thị" htmlFor="provider-name" error={errors.fullName}>
          <input id="provider-name" className={inputClass} maxLength={120} value={form.fullName} onChange={(event) => update("fullName", event.target.value)} aria-invalid={!!errors.fullName} />
        </FormField>
        <FormField label="Địa chỉ" htmlFor="provider-address" error={errors.address}>
          <input id="provider-address" className={inputClass} maxLength={500} value={form.address} onChange={(event) => update("address", event.target.value)} aria-invalid={!!errors.address} />
        </FormField>
        <FormField
          label="Ảnh đại diện / cơ sở"
          htmlFor="provider-image-file"
          error={errors.imageFile}
          helper="URL ảnh có thể truy cập công khai; JPEG, PNG hoặc WebP, tối đa 5 MB."
        >
          <input
            id="provider-image-file"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            className={inputClass}
            aria-invalid={Boolean(errors.imageFile)}
            onChange={(event) => {
              const selected = event.currentTarget.files?.[0] ?? null;
              const imageError = profileImageValidationError(selected);
              if (imageError) {
                selectFile(null);
                setErrors((current) => ({ ...current, imageFile: imageError }));
                return;
              }
              selectFile(selected);
              setErrors((current) => ({ ...current, imageFile: undefined }));
              setFormError("");
            }}
          />
          {previewUrl && (
            <SafeImage
              src={previewUrl}
              alt="Ảnh xem trước hồ sơ nhà cung cấp"
              className="mt-2 h-20 w-20 rounded-md"
            />
          )}
        </FormField>
        <FormField label="Mô tả" htmlFor="provider-description" error={errors.description}>
          <textarea id="provider-description" className={`${inputClass} min-h-28 py-2`} maxLength={1000} value={form.description} onChange={(event) => update("description", event.target.value)} aria-invalid={!!errors.description} />
        </FormField>
        <fieldset className="sm:row-span-2">
          <legend className="mb-1.5 text-sm font-semibold text-text">Danh mục dịch vụ</legend>
          <div className="grid gap-2 rounded-md border border-border p-3">
            {categories.map((category) => (
              <label key={category.id} className="flex min-h-10 items-center gap-2 text-sm">
                <input type="checkbox" checked={form.categoryIds.includes(category.id)} onChange={(event) => update("categoryIds", event.target.checked
                  ? [...form.categoryIds, category.id]
                  : form.categoryIds.filter((id) => id !== category.id))} />
                {category.name}
              </label>
            ))}
            {!categories.length && <p className="text-sm text-muted">Không tải được danh mục dịch vụ.</p>}
          </div>
          {errors.categoryIds && <p role="alert" className="mt-1.5 text-[13px] text-danger">{errors.categoryIds}</p>}
        </fieldset>
        <div className="sm:col-span-2 sm:justify-self-end">
          <Button type="submit" loading={busy} disabled={!accounts.length || !categories.length}>Tạo hồ sơ</Button>
        </div>
      </form>
    </section>
  );
}
