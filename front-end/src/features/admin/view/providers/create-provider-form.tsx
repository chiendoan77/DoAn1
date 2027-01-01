"use client";

import { Textarea } from "@/shared/ui/textarea";
import { Select } from "@/shared/ui/select";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { ProfileImageComparison } from "@/shared/components/profile-image-comparison";
import {
  useAdminCreateProviderFormViewModel,
  type AdminCreateProviderFormProps,
} from "@/features/admin/view-model/use-create-provider-form";

export function AdminCreateProviderForm(props: AdminCreateProviderFormProps) {
  const {
    form,
    errors,
    formError,
    busy,
    previewUrl,
    selectAccount,
    update,
    handleImageChange,
    submit,
  } = useAdminCreateProviderFormViewModel(props);

  const { accounts, categories } = props;
  const inputClass =
    "min-h-11 w-full rounded-md border border-border bg-surface px-3 text-sm";

  return (
    <section className="rounded-lg border border-border bg-surface p-4 sm:p-6">
      <h2 className="text-xl font-bold text-text">Tạo hồ sơ nhà cung cấp</h2>
      <p className="mt-1 text-sm text-muted">
        Hồ sơ được tạo ở trạng thái đã duyệt và gắn với tài khoản đang hoạt
        động.
      </p>
      {formError && (
        <p
          role="alert"
          className="mt-4 rounded-md bg-danger-bg p-3 text-sm text-danger"
        >
          {formError}
        </p>
      )}
      <form
        className="mt-5 grid gap-4 sm:grid-cols-2"
        onSubmit={(event) => void submit(event)}
        noValidate
      >
        <FormField
          label="Tài khoản nhà cung cấp"
          htmlFor="provider-account"
          error={errors.identityAccountId}
        >
          <Select
            id="provider-account"
            className={inputClass}
            value={form.identityAccountId}
            onChange={(event) => selectAccount(event.target.value)}
            aria-invalid={!!errors.identityAccountId}
          >
            <option value="">Chọn tài khoản</option>
            {accounts.map((account) => (
              <option key={account.id} value={account.id}>
                {account.fullName} · {account.email || account.phoneNumber}
              </option>
            ))}
          </Select>
          {!accounts.length && (
            <p className="mt-1 text-xs text-muted">
              Không có tài khoản nhà cung cấp đang hoạt động trong danh sách
              hiện tải.
            </p>
          )}
        </FormField>
        <FormField
          label="Tên hiển thị"
          htmlFor="provider-name"
          error={errors.fullName}
        >
          <input
            id="provider-name"
            className={inputClass}
            maxLength={120}
            value={form.fullName}
            onChange={(event) => update("fullName", event.target.value)}
            aria-invalid={!!errors.fullName}
          />
        </FormField>
        <FormField
          label="Địa chỉ"
          htmlFor="provider-address"
          error={errors.address}
        >
          <input
            id="provider-address"
            className={inputClass}
            maxLength={500}
            value={form.address}
            onChange={(event) => update("address", event.target.value)}
            aria-invalid={!!errors.address}
          />
        </FormField>
        <div className="sm:col-span-2">
          <FormField
            label="Ảnh đại diện / cơ sở"
            htmlFor="provider-image-file"
            error={errors.imageFile}
            helper="JPEG, PNG hoặc WebP, tối đa 5 MB."
          >
            <input
              id="provider-image-file"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              className={inputClass}
              aria-invalid={Boolean(errors.imageFile)}
              onChange={(event) =>
                handleImageChange(event.currentTarget.files?.[0] ?? null)
              }
            />
            <ProfileImageComparison
              selectedImageUrl={previewUrl}
              imageClassName="h-36 w-full rounded-md"
            />
          </FormField>
        </div>
        <FormField
          label="Mô tả"
          htmlFor="provider-description"
          error={errors.description}
        >
          <Textarea
            id="provider-description"
            className={`${inputClass} min-h-28 py-2`}
            maxLength={1000}
            value={form.description}
            onChange={(event) => update("description", event.target.value)}
            aria-invalid={!!errors.description}
          />
        </FormField>
        <fieldset className="sm:row-span-2">
          <legend className="mb-1.5 text-sm font-semibold text-text">
            Danh mục dịch vụ
          </legend>
          <div className="grid gap-2 rounded-md border border-border p-3">
            {categories.map((category) => (
              <label
                key={category.id}
                className="flex min-h-10 items-center gap-2 text-sm"
              >
                <input
                  type="checkbox"
                  checked={form.categoryIds.includes(category.id)}
                  onChange={(event) =>
                    update(
                      "categoryIds",
                      event.target.checked
                        ? [...form.categoryIds, category.id]
                        : form.categoryIds.filter((id) => id !== category.id),
                    )
                  }
                />
                {category.name}
              </label>
            ))}
            {!categories.length && (
              <p className="text-sm text-muted">
                Không tải được danh mục dịch vụ.
              </p>
            )}
          </div>
          {errors.categoryIds && (
            <p role="alert" className="mt-1.5 text-xs text-danger">
              {errors.categoryIds}
            </p>
          )}
        </fieldset>
        <div className="sm:col-span-2 sm:justify-self-end">
          <Button
            type="submit"
            loading={busy}
            disabled={!accounts.length || !categories.length}
          >
            Tạo hồ sơ
          </Button>
        </div>
      </form>
    </section>
  );
}
