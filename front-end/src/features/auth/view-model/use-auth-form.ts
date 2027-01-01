import { FormEvent, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { profileImageValidationError } from "@/lib/client/api";
import { createEmptyAuthForm } from "@/features/auth/model/auth-form-types";
import type {
  AuthFormData,
  AuthRole,
} from "@/features/auth/model/auth-form-types";
import { useSession } from "@/shared/state/session";
import { homeForRole } from "@/shared/utils/dashboard-links";
import { useCategories } from "@/shared/view-model/use-categories";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import { uploadProviderImage } from "@/shared/model/profiles";
import {
  loginAccount,
  applyAsProvider,
  createCustomerProfile,
  verifyCode,
  resendCode,
  registerAccount,
} from "../model/auth";

export type AuthFormProps = {
  mode: "login" | "register";
  defaultRole?: "CUSTOMER" | "PROVIDER";
};

export function useAuthFormViewModel({
  mode,
  defaultRole = "CUSTOMER",
}: AuthFormProps) {
  const router = useRouter();
  const next = useSearchParams().get("next");
  const nextPath =
    next?.startsWith("/") && !next.startsWith("//") && !/[\\\r\n\t]/.test(next)
      ? next
      : "/";
  const { refresh } = useSession();
  const [role, setRole] = useState<AuthRole>(defaultRole);
  const {
    categories,
    loading: categoriesLoading,
    error: categoriesError,
  } = useCategories(mode === "register" && role === "PROVIDER");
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
      if (
        current.categoryIds.includes(categoryId) &&
        current.categoryIds.length === 1
      )
        return current;
      return {
        ...current,
        categoryIds: current.categoryIds.includes(categoryId)
          ? current.categoryIds.filter((item) => item !== categoryId)
          : [...current.categoryIds, categoryId],
      };
    });
  }

  async function finishRegistration() {
    await loginAccount(form);

    if (role === "PROVIDER") {
      if (!imageFile) {
        throw new Error("Vui lòng chọn ảnh hồ sơ nhà cung cấp.");
      }
      const uploadedImage = await uploadProviderImage(imageFile);
      const profile = await applyAsProvider(form, uploadedImage);
      setVerificationPending(false);
      setNotice(
        `Đã tạo tài khoản. Hồ sơ nhà cung cấp đang ${profile.status === "PENDING" ? "chờ Admin duyệt" : profile.status.toLowerCase()}.`,
      );
      return;
    }

    await createCustomerProfile(form);

    router.push(nextPath);
  }

  async function verifyEmail() {
    setBusy(true);
    setError("");
    setNotice("");
    let emailVerified = false;
    try {
      await verifyCode(form, verificationCode);
      emailVerified = true;
      await finishRegistration();
    } catch (cause) {
      const message =
        cause instanceof Error ? cause.message : "Không thể hoàn tất yêu cầu.";
      setError(
        emailVerified
          ? `Email đã được xác thực nhưng chưa thể hoàn tất đăng nhập và hồ sơ: ${message}`
          : message,
      );
    } finally {
      setBusy(false);
    }
  }

  async function resendVerificationCode() {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const response = await resendCode(form);
      setNotice(response.message);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không thể gửi lại mã xác thực.",
      );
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
    if (
      mode === "register" &&
      role === "PROVIDER" &&
      form.categoryIds.length === 0
    ) {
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
        await registerAccount(form, role);
        setVerificationPending(true);
        setNotice(
          "Mã xác thực đã được gửi đến email của bạn. Vui lòng nhập mã gồm 8 chữ số.",
        );
        return;
      }

      const login = await loginAccount(form);
      await refresh();

      router.push(nextPath === "/" ? homeForRole(login.account.role) : nextPath);
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không thể hoàn tất yêu cầu.",
      );
    } finally {
      setBusy(false);
    }
  }

  const isRegister = mode === "register";

  return {
    categories,
    categoriesLoading,
    categoriesError,
    role,
    setRole,
    showPassword,
    setShowPassword,
    busy,
    verificationPending,
    verificationCode,
    setVerificationCode,
    error,
    notice,
    fieldErrors,
    previewUrl,
    form,
    update,
    fieldError,
    clearFieldError,
    handleImageChange,
    toggleCategory,
    resendVerificationCode,
    submit,
    isRegister,
  };
}
