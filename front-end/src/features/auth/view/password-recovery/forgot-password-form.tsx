"use client";

import { Mail, ArrowLeft } from "lucide-react";
import Link from "next/link";
import { AuthLayout } from "@/shared/layout/auth-layout";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { useForgotPasswordFormViewModel } from "@/features/auth/view-model/use-forgot-password-form";

export function ForgotPasswordForm() {
  const { email, setEmail, busy, error, submitted, submit } =
    useForgotPasswordFormViewModel();

  return (
    <AuthLayout
      eyebrow="Khôi phục tài khoản"
      title="Quên mật khẩu?"
      description="Nhập email đã đăng ký. Nếu tài khoản tồn tại, hướng dẫn đặt lại mật khẩu sẽ được gửi đến email đó."
      compact
    >
      {submitted ? (
        <div
          role="status"
          className="rounded-md border border-success/20 bg-success-bg p-4 text-sm leading-6 text-success"
        >
          Nếu tài khoản tồn tại, hướng dẫn đặt lại mật khẩu đã được xử lý. Hãy
          kiểm tra hộp thư của bạn.
        </div>
      ) : (
        <form onSubmit={submit} className="grid gap-5">
          <FormField htmlFor="reset-email" label="Email">
            <Input
              icon={<Mail />}
              id="reset-email"
              name="email"
              type="email"
              autoComplete="email"
              required
              maxLength={320}
              value={email}
              onChange={(event) => setEmail(event.target.value)}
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
            Gửi hướng dẫn
          </Button>
        </form>
      )}
      <p className="mt-5 text-center text-sm text-muted">
        <Link className="action secondary" href="/login">
          <ArrowLeft aria-hidden /> Quay lại đăng nhập
        </Link>
      </p>
    </AuthLayout>
  );
}
