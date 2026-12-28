import { FormEvent, useState } from "react";
import { useSearchParams } from "next/navigation";
import { resetPassword } from "../model/reset-password";

export function useResetPasswordFormViewModel() {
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
      await resetPassword(token, password);
      setSubmitted(true);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.",
      );
    } finally {
      setBusy(false);
    }
  }

  return {
    hasToken: Boolean(token),
    password,
    setPassword,
    busy,
    error,
    submitted,
    submit,
  };
}
