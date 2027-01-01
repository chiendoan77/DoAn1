"use client";

import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";

type Props = {
  email: string;
  code: string;
  notice: string;
  error: string;
  busy: boolean;
  onCodeChange: (code: string) => void;
  onResend: () => void;
};

export function EmailVerificationStep({
  email,
  code,
  notice,
  error,
  busy,
  onCodeChange,
  onResend,
}: Props) {
  return (
    <>
      <p className="text-sm leading-6 text-muted">
        Nhập mã 8 chữ số đã gửi đến{" "}
        <strong className="text-text">{email}</strong> để xác thực email và tiếp
        tục.
      </p>
      {notice && (
        <p
          role="status"
          className="rounded-md border border-success/20 bg-success-bg px-3 py-2 text-sm leading-6 text-success"
        >
          {notice}
        </p>
      )}
      <FormField htmlFor="verificationCode" label="Mã xác thực email">
        <Input
          id="verificationCode"
          name="verificationCode"
          type="text"
          inputMode="numeric"
          autoComplete="one-time-code"
          autoFocus
          required
          minLength={8}
          maxLength={8}
          pattern="[0-9]{8}"
          value={code}
          onChange={(event) => onCodeChange(event.target.value)}
          placeholder="Nhập mã 8 chữ số"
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
      <Button type="submit" size="lg" loading={busy} className="w-full">
        Xác thực email
      </Button>
      <Button
        type="button"
        variant="secondary"
        loading={busy}
        onClick={onResend}
        className="w-full"
      >
        Gửi lại mã
      </Button>
    </>
  );
}
