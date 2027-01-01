"use client";

import { useState } from "react";
import { Eye, EyeOff, LockKeyhole } from "lucide-react";
import Link from "next/link";
import { AuthLayout } from "@/shared/layout/auth-layout";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { useResetPasswordFormViewModel } from "@/features/auth/view-model/use-reset-password-form";

export function ResetPasswordForm() {
  const [visible, setVisible] = useState(false);
  const { hasToken, password, setPassword, busy, error, submitted, submit } =
    useResetPasswordFormViewModel();

  return (
    <AuthLayout
      eyebrow="Bảo mật tài khoản"
      title="Tạo mật khẩu mới"
      description="Mật khẩu mới cần có ít nhất 8 ký tự."
      compact
    >
      {submitted ? (
        <div
          role="status"
          className="rounded-md border border-success/20 bg-success-bg p-4 text-sm leading-6 text-success"
        >
          Mật khẩu đã được cập nhật.{" "}
          <Link href="/login" className="font-bold underline">
            Đăng nhập
          </Link>
        </div>
      ) : !hasToken ? (
        <p
          role="alert"
          className="rounded-md bg-danger-bg p-4 text-sm text-danger"
        >
          Liên kết đặt lại mật khẩu không có mã hợp lệ.
        </p>
      ) : (
        <form onSubmit={submit} className="grid gap-5">
          <FormField htmlFor="new-password" label="Mật khẩu mới">
            <Input
              id="new-password"
              name="newPassword"
              type={visible ? "text" : "password"}
              icon={<LockKeyhole />}
              trailing={
                <button
                  type="button"
                  className="grid size-9 place-items-center text-muted"
                  aria-label={visible ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
                  onClick={() => setVisible(!visible)}
                >
                  {visible ? <EyeOff size={20} /> : <Eye size={20} />}
                </button>
              }
              autoComplete="new-password"
              required
              minLength={8}
              maxLength={72}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
          </FormField>
          {error && (
            <p
              role="alert"
              className="rounded-md bg-danger-bg p-3 text-sm text-danger"
            >
              {error}
            </p>
          )}
          <Button type="submit" size="lg" loading={busy} className="w-full">
            Đặt lại mật khẩu
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
