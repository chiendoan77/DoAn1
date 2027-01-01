"use client";

import { EmailVerificationStep } from "@/features/auth/view/registration/email-verification-step";
import { AuthFormSubmit } from "@/features/auth/view/auth-form-submit";
import { AuthFormLinks } from "@/features/auth/view/auth-form-links";
import { LoginIdentifierField } from "@/features/auth/view/login-identifier-field";
import { RegistrationFields } from "@/features/auth/view/registration/registration-fields";
import { AuthLayout } from "@/shared/layout/auth-layout";
import {
  useAuthFormViewModel,
  type AuthFormProps,
} from "../view-model/use-auth-form";

export function AuthForm(props: AuthFormProps) {
  const {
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
  } = useAuthFormViewModel(props);

  return (
    <AuthLayout
      compact={isRegister}
      eyebrow={isRegister ? "Bắt đầu cùng Nhà Tốt" : "Chào mừng trở lại"}
      title={isRegister ? "Tạo tài khoản" : "Đăng nhập"}
      description={
        isRegister
          ? "Thông tin cá nhân được dùng để quản lý lịch hẹn và hồ sơ của bạn."
          : "Dùng email hoặc số điện thoại đã đăng ký."
      }
    >
      <form className="space-y-5" onSubmit={(event) => void submit(event)}>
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

      <AuthFormLinks mode={props.mode} />
    </AuthLayout>
  );
}
