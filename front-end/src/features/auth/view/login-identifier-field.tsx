"use client";

import type { FormEvent } from "react";
import { Mail } from "lucide-react";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";

type Props = {
  value: string;
  error?: string;
  onInvalid: (
    event: FormEvent<HTMLInputElement | HTMLTextAreaElement>,
    fieldName: string,
  ) => void;
  onClearError: (fieldName: string) => void;
  onChange: (value: string) => void;
};

export function LoginIdentifierField({
  value,
  error,
  onInvalid,
  onClearError,
  onChange,
}: Props) {
  return (
    <FormField htmlFor="email" label="Email hoặc số điện thoại" error={error}>
      <Input
        id="email"
        name="email"
        required
        autoComplete="username"
        placeholder="ban@example.com hoặc 090…"
        icon={<Mail />}
        invalid={Boolean(error)}
        value={value}
        onInvalid={(event) => onInvalid(event, "Email hoặc số điện thoại")}
        onInput={() => onClearError("email")}
        onChange={(event) => onChange(event.target.value)}
      />
    </FormField>
  );
}
