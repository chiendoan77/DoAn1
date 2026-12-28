import { FormEvent, useState } from "react";
import { requestReset } from "../model/forgot-password";

export function useForgotPasswordFormViewModel() {
  const [email, setEmail] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [submitted, setSubmitted] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await requestReset(email);
      setSubmitted(true);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không thể gửi yêu cầu đặt lại mật khẩu.",
      );
    } finally {
      setBusy(false);
    }
  }

  return {
    email,
    setEmail,
    busy,
    error,
    submitted,
    submit,
  };
}
