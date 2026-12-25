"use client";

import { Textarea } from "@/shared/ui/textarea";
import type { FormEvent } from "react";
import {
  Building2,
  Image as ImageIcon,
  Mail,
  MapPin,
  Phone,
  Tag,
  UserRound,
} from "lucide-react";
import type { ServiceCategory } from "@/lib/api";
import { CategoryIcon } from "@/shared/components/category-icon";
import { ProfileImageComparison } from "@/shared/ui/profile-image-comparison";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { RoleCard } from "@/shared/ui/role-card";
import { Skeleton } from "@/shared/ui/skeleton";
import type { AuthFormData, AuthRole } from "../model/auth-form-types";

type Props = {
  role: AuthRole;
  form: AuthFormData;
  fieldErrors: Record<string, string>;
  categories: ServiceCategory[];
  categoriesLoading: boolean;
  categoriesError: string;
  previewUrl: string | null;
  onRoleChange: (role: AuthRole) => void;
  onUpdate: (field: keyof AuthFormData, value: string) => void;
  onFieldError: (
    event: FormEvent<HTMLInputElement | HTMLTextAreaElement>,
    fieldName: string,
  ) => void;
  onClearFieldError: (fieldName: string) => void;
  onToggleCategory: (categoryId: string) => void;
  onImageChange: (file: File | null) => void;
};

export function RegistrationFields({
  role,
  form,
  fieldErrors,
  categories,
  categoriesLoading,
  categoriesError,
  previewUrl,
  onRoleChange,
  onUpdate,
  onFieldError,
  onClearFieldError,
  onToggleCategory,
  onImageChange,
}: Props) {
  return (
    <>
      <fieldset>
        <legend className="mb-2 text-sm font-semibold text-text">
          Tôi muốn tham gia với vai trò
        </legend>
        <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
          <RoleCard
            selected={role === "CUSTOMER"}
            title="Khách hàng"
            description="Đặt lịch dịch vụ"
            icon={<UserRound />}
            onClick={() => onRoleChange("CUSTOMER")}
          />
          <RoleCard
            selected={role === "PROVIDER"}
            title="Nhà cung cấp"
            description="Cung cấp dịch vụ"
            icon={<Building2 />}
            onClick={() => onRoleChange("PROVIDER")}
          />
        </div>
      </fieldset>

      <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
        <FormField htmlFor="fullName" label="Họ và tên" error={fieldErrors.fullName}>
          <Input
            id="fullName"
            name="fullName"
            required
            autoComplete="name"
            maxLength={120}
            icon={<UserRound />}
            invalid={Boolean(fieldErrors.fullName)}
            value={form.fullName}
            onInvalid={(event) => onFieldError(event, "Họ và tên")}
            onInput={() => onClearFieldError("fullName")}
            onChange={(event) => onUpdate("fullName", event.target.value)}
          />
        </FormField>
        <FormField htmlFor="username" label="Tên đăng nhập" error={fieldErrors.username}>
          <Input
            id="username"
            name="username"
            required
            autoComplete="username"
            minLength={3}
            maxLength={40}
            pattern="(?:[a-zA-Z0-9._]|-)+"
            icon={<Tag />}
            invalid={Boolean(fieldErrors.username)}
            value={form.username}
            onInvalid={(event) => onFieldError(event, "Tên đăng nhập")}
            onInput={() => onClearFieldError("username")}
            onChange={(event) => onUpdate("username", event.target.value)}
          />
        </FormField>
      </div>

      <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
        <FormField htmlFor="email" label="Email" error={fieldErrors.email}>
          <Input
            id="email"
            name="email"
            required
            type="email"
            autoComplete="email"
            maxLength={320}
            placeholder="ban@example.com"
            icon={<Mail />}
            invalid={Boolean(fieldErrors.email)}
            value={form.email}
            onInvalid={(event) => onFieldError(event, "Email")}
            onInput={() => onClearFieldError("email")}
            onChange={(event) => onUpdate("email", event.target.value)}
          />
        </FormField>
        <FormField
          htmlFor="phoneNumber"
          label="Số điện thoại"
          error={fieldErrors.phoneNumber}
        >
          <Input
            id="phoneNumber"
            name="phoneNumber"
            required
            type="tel"
            autoComplete="tel"
            pattern="\+?[0-9][0-9 \(\)\-]{7,22}"
            placeholder="+84…"
            icon={<Phone />}
            invalid={Boolean(fieldErrors.phoneNumber)}
            value={form.phoneNumber}
            onInvalid={(event) => onFieldError(event, "Số điện thoại")}
            onInput={() => onClearFieldError("phoneNumber")}
            onChange={(event) => onUpdate("phoneNumber", event.target.value)}
          />
        </FormField>
      </div>

      {role === "CUSTOMER" ? (
        <FormField
          htmlFor="address"
          label="Địa chỉ mặc định để đặt lịch"
          error={fieldErrors.address}
        >
          <Input
            id="address"
            name="address"
            required
            maxLength={500}
            placeholder="Số nhà, đường, quận/huyện"
            icon={<MapPin />}
            invalid={Boolean(fieldErrors.address)}
            value={form.address}
            onInvalid={(event) => onFieldError(event, "Địa chỉ mặc định")}
            onInput={() => onClearFieldError("address")}
            onChange={(event) => onUpdate("address", event.target.value)}
          />
        </FormField>
      ) : (
        <div className="grid grid-cols-1 gap-x-3 gap-y-5 rounded-md border border-border bg-bg p-3 sm:grid-cols-2">
          <div className="col-span-full">
            <p className="text-sm font-semibold text-text">Thông tin hồ sơ dịch vụ</p>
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
      )}
    </>
  );
}
