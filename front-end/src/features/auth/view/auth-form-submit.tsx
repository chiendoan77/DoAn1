"use client";

import Link from "next/link";
import type { FormEvent } from "react";
import { Eye, EyeOff, LockKeyhole } from "lucide-react";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import type { AuthFormData, AuthRole } from "../model/auth-form-types";

type Props = {
  isRegister: boolean;
  role: AuthRole;
  form: AuthFormData;
  fieldErrors: Record<string, string>;
  error: string;
  notice: string;
  busy: boolean;
  showPassword: boolean;
  categoriesLoading: boolean;
  categoriesError: string;
  categoriesCount: number;
  onFieldError: (
    event: FormEvent<HTMLInputElement | HTMLTextAreaElement>,
    fieldName: string,
  ) => void;
  onClearFieldError: (fieldName: string) => void;
  onUpdate: (field: keyof AuthFormData, value: string) => void;
  onTogglePassword: () => void;
};

export function AuthFormSubmit({
  isRegister,
  role,
  form,
  fieldErrors,
  error,
  notice,
  busy,
  showPassword,
  categoriesLoading,
  categoriesError,
  categoriesCount,
  onFieldError,
  onClearFieldError,
  onUpdate,
  onTogglePassword,
}: Props) {
  return (
    <>
      <FormField
        htmlFor="password"
        label="Mật khẩu"
        helper={isRegister ? "Tối thiểu 8 ký tự" : undefined}
        error={fieldErrors.password}
      >
        <Input
          id="password"
          name="password"
          required
          autoComplete={isRegister ? "new-password" : "current-password"}
          minLength={isRegister ? 8 : undefined}
          maxLength={72}
          type={showPassword ? "text" : "password"}
          icon={<LockKeyhole />}
          invalid={Boolean(fieldErrors.password)}
          value={form.password}
          onInvalid={(event) => onFieldError(event, "Mật khẩu")}
          onInput={() => onClearFieldError("password")}
          onChange={(event) => onUpdate("password", event.target.value)}
          trailing={
            <button
              type="button"
              onClick={onTogglePassword}
              className="grid h-9 w-9 place-items-center rounded-md text-muted hover:bg-brand-50 hover:text-brand-700"
              aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
            >
              {showPassword ? (
                <EyeOff className="h-5 w-5" />
              ) : (
                <Eye className="h-5 w-5" />
              )}
            </button>
          }
        />
      </FormField>

      {error && (
        <p
          role="alert"
          className="rounded-md border border-danger/20 bg-danger-bg px-3 py-2 text-sm leading-6 text-danger"
        >
          {error}
        </p>
      )}
      {notice && (
        <p
          role="status"
          className="rounded-md border border-success/20 bg-success-bg px-3 py-2 text-sm leading-6 text-success"
        >
          {notice}{" "}
          <Link
            className="font-semibold underline"
            href="/provider-dashboard/profile"
          >
            Xem hồ sơ
          </Link>
        </p>
      )}

      <Button
        type="submit"
        size="lg"
        loading={busy}
        disabled={
          isRegister &&
          role === "PROVIDER" &&
          (categoriesLoading || Boolean(categoriesError) || !categoriesCount)
        }
        className="w-full"
      >
        {busy ? "Đang xử lý…" : isRegister ? "Tạo tài khoản" : "Đăng nhập"}
      </Button>
    </>
  );
}
