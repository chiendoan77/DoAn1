"use client";

import { FormEvent, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Account,
  CustomerProfile,
  OwnProviderProfile,
  apiRequest,
  profileImageValidationError,
  uploadProfileImage,
} from "@/lib/api";
import { EmailVerificationStep } from "@/features/auth/email-verification-step";
import { AuthFormSubmit } from "@/features/auth/auth-form-submit";
import { AuthFormLinks } from "@/features/auth/auth-form-links";
import { LoginIdentifierField } from "@/features/auth/login-identifier-field";
import { RegistrationFields } from "@/features/auth/registration-fields";
import { createEmptyAuthForm } from "@/features/auth/auth-form-types";
import type { AuthFormData, AuthRole } from "@/features/auth/auth-form-types";
import { AuthLayout } from "@/shared/layout/auth-layout";
import { useSession } from "@/shared/state/session";
import { useCategories } from "@/shared/hooks/use-categories";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";

type Props = {
  mode: "login" | "register";
  defaultRole?: "CUSTOMER" | "PROVIDER";
};

export function AuthForm({ mode, defaultRole = "CUSTOMER" }: Props) {
  const router = useRouter();
  const { refresh } = useSession();
  const { categories, loading: categoriesLoading, error: categoriesError } = useCategories();
  const [role, setRole] = useState<AuthRole>(defaultRole);
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const [verificationPending, setVerificationPending] = useState(false);
  const [verificationCode, setVerificationCode] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();
  const [form, setForm] = useState<AuthFormData>(createEmptyAuthForm);

  function update(field: keyof typeof form, value: string) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  function fieldError(
    event: FormEvent<HTMLInputElement | HTMLTextAreaElement>,
    fieldName: string,
  ) {
    const input = event.currentTarget;
    const message = input.validity.valueMissing
      ? `${fieldName} không được để trống.`
      : input.validity.typeMismatch
        ? `${fieldName} không đúng định dạng.`
        : input.validity.patternMismatch
          ? `${fieldName} không đúng định dạng.`
          : input.validity.tooShort
            ? `${fieldName} chưa đủ độ dài tối thiểu.`
            : input.validity.tooLong
              ? `${fieldName} vượt quá độ dài cho phép.`
              : `${fieldName} không hợp lệ.`;
    setFieldErrors((current) => ({ ...current, [input.name]: message }));
  }

  function clearFieldError(fieldName: string) {
    setFieldErrors((current) => {
      const next = { ...current };
      delete next[fieldName];
      return next;
    });
  }

  function handleImageChange(file: File | null) {
    const imageError = profileImageValidationError(file);
    if (imageError) {
      selectFile(null);
      setFieldErrors((current) => ({ ...current, imageFile: imageError }));
      return;
    }
    clearFieldError("imageFile");
    selectFile(file);
  }

  function toggleCategory(categoryId: string) {
    setForm((current) => {
      if (current.categoryIds.includes(categoryId) && current.categoryIds.length === 1) return current;
      return {
        ...current,
        categoryIds: current.categoryIds.includes(categoryId)
          ? current.categoryIds.filter((item) => item !== categoryId)
          : [...current.categoryIds, categoryId],
      };
    });
  }

  async function finishRegistration() {
    await apiRequest<{ account: Account }>("auth/login", {
      method: "POST",
      body: JSON.stringify({
        identifier: form.email,
        password: form.password,
      }),
    });

    if (role === "PROVIDER") {
      if (!imageFile) {
        throw new Error("Vui lòng chọn ảnh hồ sơ nhà cung cấp.");
      }
      const uploadedImage = await uploadProfileImage("provider/profile/image", imageFile);
      const profile = await apiRequest<OwnProviderProfile>("provider/applications", {
        method: "POST",
        body: JSON.stringify({
          fullName: form.fullName,
          phoneNumber: form.phoneNumber,
          categoryIds: form.categoryIds,
          address: form.address,
          imageUrl: uploadedImage.imageUrl,
          description: form.description,
        }),
      });
      setVerificationPending(false);
      setNotice(`Đã tạo tài khoản. Hồ sơ nhà cung cấp đang ${profile.status === "PENDING" ? "chờ Admin duyệt" : profile.status.toLowerCase()}.`);
      return;
    }

    await apiRequest<CustomerProfile>("customer/profile", {
      method: "PUT",
      body: JSON.stringify({
        displayName: form.fullName,
        phoneNumber: form.phoneNumber,
        defaultAddress: form.address,
        avatarUrl: null,
      }),
    });

    const next = new URLSearchParams(window.location.search).get("next");
    router.push(next?.startsWith("/") && !next.startsWith("//") ? next : "/");
  }

  async function verifyEmail() {
    setBusy(true);
    setError("");
    setNotice("");
    let emailVerified = false;
    try {
      await apiRequest("auth/email-verification/verify", {
        method: "POST",
        body: JSON.stringify({ email: form.email, code: verificationCode }),
      });
      emailVerified = true;
      await finishRegistration();
    } catch (cause) {
      const message = cause instanceof Error ? cause.message : "Không thể hoàn tất yêu cầu.";
      setError(emailVerified
        ? `Email đã được xác thực nhưng chưa thể hoàn tất đăng nhập và hồ sơ: ${message}`
        : message);
    } finally {
      setBusy(false);
    }
  }

  async function resendVerificationCode() {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const response = await apiRequest<{ message: string }>("auth/email-verification/resend", {
        method: "POST",
        body: JSON.stringify({ email: form.email }),
      });
      setNotice(response.message);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể gửi lại mã xác thực.");
    } finally {
      setBusy(false);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (verificationPending) {
      await verifyEmail();
      return;
    }
    if (mode === "register" && role === "PROVIDER" && form.categoryIds.length === 0) {
      setError("Vui lòng chọn ít nhất một danh mục dịch vụ.");
      return;
    }

    if (mode === "register" && role === "PROVIDER") {
      const imageError = profileImageValidationError(imageFile);
      if (!imageFile || imageError) {
        setFieldErrors((current) => ({
          ...current,
          imageFile: imageError ?? "Vui lòng chọn ảnh hồ sơ nhà cung cấp.",
        }));
        return;
      }
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      if (mode === "register") {
        await apiRequest<Account>("auth/register", {
          method: "POST",
          body: JSON.stringify({
            email: form.email,
            phoneNumber: form.phoneNumber,
            username: form.username,
            fullName: form.fullName,
            password: form.password,
            role,
          }),
        });
        setVerificationPending(true);
        setNotice("Mã xác thực đã được gửi đến email của bạn. Vui lòng nhập mã gồm 8 chữ số.");
        return;
      }

      const login = await apiRequest<{ account: Account }>("auth/login", {
        method: "POST",
        body: JSON.stringify({
          identifier: form.email,
          password: form.password,
        }),
      });
      await refresh();

      if (login.account.role === "ADMIN") {
        router.push("/admin/providers");
        return;
      }
      const next = new URLSearchParams(window.location.search).get("next");
      router.push(next?.startsWith("/") && !next.startsWith("//") ? next : "/");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể hoàn tất yêu cầu.");
    } finally {
      setBusy(false);
    }
  }

  const isRegister = mode === "register";

  return (
    <AuthLayout
      compact={isRegister}
      eyebrow={isRegister ? "Bắt đầu cùng Nhà Tốt" : "Chào mừng trở lại"}
      title={isRegister ? "Tạo tài khoản" : "Đăng nhập"}
      description={isRegister
        ? "Thông tin cá nhân được dùng để quản lý lịch hẹn và hồ sơ của bạn."
        : "Dùng email hoặc số điện thoại đã đăng ký."}
    >
      <form className={isRegister ? "space-y-2.5" : "space-y-4"} onSubmit={(event) => void submit(event)}>
        {verificationPending ? (
          <EmailVerificationStep
            email={form.email}
            code={verificationCode}
            notice={notice}
            error={error}
            busy={busy}
            onCodeChange={setVerificationCode}
            onResend={() => void resendVerificationCode()}
          />
        ) : (
          <>
        {isRegister ? (
          <RegistrationFields
            role={role}
            form={form}
            fieldErrors={fieldErrors}
            categories={categories}
            categoriesLoading={categoriesLoading}
            categoriesError={categoriesError}
            previewUrl={previewUrl}
            onRoleChange={setRole}
            onUpdate={update}
            onFieldError={fieldError}
            onClearFieldError={clearFieldError}
            onToggleCategory={toggleCategory}
            onImageChange={handleImageChange}
          />
        ) : (
          <LoginIdentifierField
            value={form.email}
            error={fieldErrors.email}
            onInvalid={fieldError}
            onClearError={clearFieldError}
            onChange={(value) => update("email", value)}
          />
        )}

        <AuthFormSubmit
          isRegister={isRegister}
          role={role}
          form={form}
          fieldErrors={fieldErrors}
          error={error}
          notice={notice}
          busy={busy}
          showPassword={showPassword}
          categoriesLoading={categoriesLoading}
          categoriesError={categoriesError}
          categoriesCount={categories.length}
          onFieldError={fieldError}
          onClearFieldError={clearFieldError}
          onUpdate={update}
          onTogglePassword={() => setShowPassword((current) => !current)}
        />
          </>
        )}
      </form>

      <AuthFormLinks mode={mode} />
    </AuthLayout>
  );
}
