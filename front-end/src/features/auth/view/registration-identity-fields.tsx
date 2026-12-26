import { Mail, Phone, Tag, UserRound } from "lucide-react";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import type { RegistrationIdentityProps } from "./registration-field-types";

export function RegistrationIdentityFields({
  form,
  fieldErrors,
  onUpdate,
  onFieldError,
  onClearFieldError,
}: RegistrationIdentityProps) {
  return (
    <>
      <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
        <FormField
          htmlFor="fullName"
          label="Họ và tên"
          error={fieldErrors.fullName}
        >
          <Input
            id="fullName"
            name="fullName"
            required
            autoComplete="name"
            maxLength={120}
            icon={<UserRound />}
            invalid={Boolean(fieldErrors.fullName)}
            value={form.fullName}
            onInvalid={(event) => onFieldError(event, "Họ và tên")}
            onInput={() => onClearFieldError("fullName")}
            onChange={(event) => onUpdate("fullName", event.target.value)}
          />
        </FormField>
        <FormField
          htmlFor="username"
          label="Tên đăng nhập"
          error={fieldErrors.username}
        >
          <Input
            id="username"
            name="username"
            required
            autoComplete="username"
            minLength={3}
            maxLength={40}
            pattern="(?:[a-zA-Z0-9._]|-)+"
            icon={<Tag />}
            invalid={Boolean(fieldErrors.username)}
            value={form.username}
            onInvalid={(event) => onFieldError(event, "Tên đăng nhập")}
            onInput={() => onClearFieldError("username")}
            onChange={(event) => onUpdate("username", event.target.value)}
          />
        </FormField>
      </div>

      <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
        <FormField htmlFor="email" label="Email" error={fieldErrors.email}>
          <Input
            id="email"
            name="email"
            required
            type="email"
            autoComplete="email"
            maxLength={320}
            placeholder="ban@example.com"
            icon={<Mail />}
            invalid={Boolean(fieldErrors.email)}
            value={form.email}
            onInvalid={(event) => onFieldError(event, "Email")}
            onInput={() => onClearFieldError("email")}
            onChange={(event) => onUpdate("email", event.target.value)}
          />
        </FormField>
        <FormField
          htmlFor="phoneNumber"
          label="Số điện thoại"
          error={fieldErrors.phoneNumber}
        >
          <Input
            id="phoneNumber"
            name="phoneNumber"
            required
            type="tel"
            autoComplete="tel"
            pattern="\+?[0-9][0-9 \(\)\-]{7,22}"
            placeholder="+84…"
            icon={<Phone />}
            invalid={Boolean(fieldErrors.phoneNumber)}
            value={form.phoneNumber}
            onInvalid={(event) => onFieldError(event, "Số điện thoại")}
            onInput={() => onClearFieldError("phoneNumber")}
            onChange={(event) => onUpdate("phoneNumber", event.target.value)}
          />
        </FormField>
      </div>
    </>
  );
}
