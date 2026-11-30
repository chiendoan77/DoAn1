"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { AuthLayout } from "@/shared/layout/auth-layout";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { apiRequest } from "@/lib/api";

export function ForgotPasswordForm() {
  const [email, setEmail] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [submitted, setSubmitted] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await apiRequest<{ message: string }>("auth/forgot-password", {
        method: "POST",
        body: JSON.stringify({ identifier: email.trim() }),
      });
      setSubmitted(true);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể gửi yêu cầu đặt lại mật khẩu.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthLayout eyebrow="Khôi phục tài khoản" title="Quên mật khẩu?" description="Nhập email đã đăng ký. Nếu tài khoản tồn tại, hướng dẫn đặt lại mật khẩu sẽ được gửi đến email đó." compact>
      {submitted ? (
        <div role="status" className="rounded-md border border-success/20 bg-success-bg p-4 text-sm leading-6 text-success">
          Nếu tài khoản tồn tại, hướng dẫn đặt lại mật khẩu đã được xử lý. Hãy kiểm tra hộp thư của bạn.
        </div>
      ) : (
        <form onSubmit={submit} className="grid gap-5">
          <FormField htmlFor="reset-email" label="Email">
            <Input id="reset-email" name="email" type="email" autoComplete="email" required maxLength={320} value={email} onChange={(event) => setEmail(event.target.value)} />
          </FormField>
          {error && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm text-danger">{error}</p>}
          <Button type="submit" size="lg" loading={busy} className="w-full">Gửi hướng dẫn</Button>
        </form>
      )}
      <p className="mt-5 text-center text-sm text-muted"><Link className="font-bold text-brand-700 underline" href="/login">Quay lại đăng nhập</Link></p>
    </AuthLayout>
  );
}
