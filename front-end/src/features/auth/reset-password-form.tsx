"use client";

import { FormEvent, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { AuthLayout } from "@/shared/layout/auth-layout";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import { apiRequest } from "@/lib/api";

export function ResetPasswordForm() {
  const token = useSearchParams().get("token") ?? "";
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [submitted, setSubmitted] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await apiRequest<void>("auth/reset-password", {
        method: "POST",
        body: JSON.stringify({ token, newPassword: password }),
      });
      setSubmitted(true);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthLayout eyebrow="Bảo mật tài khoản" title="Tạo mật khẩu mới" description="Mật khẩu mới cần có ít nhất 8 ký tự." compact>
      {submitted ? (
        <div role="status" className="rounded-md border border-success/20 bg-success-bg p-4 text-sm leading-6 text-success">
          Mật khẩu đã được cập nhật. <Link href="/login" className="font-bold underline">Đăng nhập</Link>
        </div>
      ) : !token ? (
        <p role="alert" className="rounded-md bg-danger-bg p-4 text-sm text-danger">Liên kết đặt lại mật khẩu không có mã hợp lệ.</p>
      ) : (
        <form onSubmit={submit} className="grid gap-5">
          <FormField htmlFor="new-password" label="Mật khẩu mới">
            <Input id="new-password" name="newPassword" type="password" autoComplete="new-password" required minLength={8} maxLength={72} value={password} onChange={(event) => setPassword(event.target.value)} />
          </FormField>
          {error && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm text-danger">{error}</p>}
          <Button type="submit" size="lg" loading={busy} className="w-full">Đặt lại mật khẩu</Button>
        </form>
      )}
    </AuthLayout>
  );
}
