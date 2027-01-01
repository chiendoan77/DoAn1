import { Image as ImageIcon, MapPin } from "lucide-react";
import { Textarea } from "@/shared/ui/textarea";
import { CategoryIcon } from "@/shared/components/category-icon";
import { ProfileImageComparison } from "@/shared/components/profile-image-comparison";
import { Skeleton } from "@/shared/ui/skeleton";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import type { RegistrationFieldsProps } from "./registration-field-types";

export function RegistrationProviderFields({
  form,
  fieldErrors,
  onUpdate,
  onFieldError,
  onClearFieldError,
  categories,
  categoriesLoading,
  categoriesError,
  previewUrl,
  onToggleCategory,
  onImageChange,
}: Omit<RegistrationFieldsProps, "role" | "onRoleChange">) {
  return (
    <div className="grid grid-cols-1 gap-x-3 gap-y-5 rounded-md border border-border bg-bg p-3 sm:grid-cols-2">
      <div className="col-span-full">
        <p className="text-sm font-semibold text-text">
          Thông tin hồ sơ dịch vụ
        </p>
        <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2">
          {categoriesLoading ? (
            <Skeleton className="col-span-full h-12" />
          ) : categoriesError ? (
            <p role="alert" className="col-span-full text-sm text-danger">
              {categoriesError}
            </p>
          ) : (
            categories.map((category) => (
              <label
                key={category.id}
                className="flex min-h-11 items-center gap-2 rounded-md border border-border bg-surface px-3 text-sm"
              >
                <input
                  type="checkbox"
                  checked={form.categoryIds.includes(category.id)}
                  disabled={
                    form.categoryIds.length === 1 &&
                    form.categoryIds.includes(category.id)
                  }
                  onChange={() => onToggleCategory(category.id)}
                />
                <CategoryIcon
                  icon={category.icon}
                  className="h-4 w-4 text-brand-600"
                  aria-hidden="true"
                />
                {category.name}
              </label>
            ))
          )}
        </div>
      </div>
      <FormField
        htmlFor="providerAddress"
        label="Địa chỉ/khu vực"
        error={fieldErrors.providerAddress}
      >
        <Input
          id="providerAddress"
          name="providerAddress"
          required
          maxLength={500}
          icon={<MapPin />}
          value={form.address}
          onChange={(event) => onUpdate("address", event.target.value)}
        />
      </FormField>
      <div className="col-span-full">
        <FormField
          htmlFor="imageFile"
          label="Ảnh đại diện / cơ sở"
          error={fieldErrors.imageFile}
          helper="JPEG, PNG hoặc WebP, tối đa 5 MB."
        >
          <Input
            id="imageFile"
            name="imageFile"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            icon={<ImageIcon />}
            invalid={Boolean(fieldErrors.imageFile)}
            onInvalid={(event) => onFieldError(event, "Ảnh hồ sơ")}
            onInput={() => onClearFieldError("imageFile")}
            onChange={(event) =>
              onImageChange(event.currentTarget.files?.[0] ?? null)
            }
          />
          <ProfileImageComparison selectedImageUrl={previewUrl} />
        </FormField>
      </div>
      <div className="col-span-full">
        <FormField
          htmlFor="description"
          label="Giới thiệu dịch vụ"
          error={fieldErrors.description}
        >
          <Textarea
            id="description"
            name="description"
            required
            maxLength={1000}
            rows={2}
            value={form.description}
            onChange={(event) => onUpdate("description", event.target.value)}
            className="w-full resize-y rounded-md border border-border bg-surface px-3.5 py-2.5 text-base outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-500/20"
          />
        </FormField>
      </div>
    </div>
  );
}
