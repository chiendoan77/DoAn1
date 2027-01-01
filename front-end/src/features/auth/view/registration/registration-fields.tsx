"use client";

import { Building2, MapPin, UserRound } from "lucide-react";
import { RoleCard } from "@/shared/components/role-card";
import { FormField } from "@/shared/ui/form-field";
import { Input } from "@/shared/ui/input";
import type { RegistrationFieldsProps } from "./registration-field-types";
import { RegistrationIdentityFields } from "./registration-identity-fields";
import { RegistrationProviderFields } from "./registration-provider-fields";

export function RegistrationFields({
  role,
  onRoleChange,
  ...fields
}: RegistrationFieldsProps) {
  const { form, fieldErrors, onUpdate, onFieldError, onClearFieldError } =
    fields;
  return (
    <>
      <fieldset>
        <legend className="mb-2 text-sm font-semibold text-text">
          Tôi muốn tham gia với vai trò
        </legend>
        <div className="grid grid-cols-1 gap-x-3 gap-y-5 sm:grid-cols-2">
          <RoleCard
            selected={role === "CUSTOMER"}
            title="Khách hàng"
            description="Đặt lịch dịch vụ"
            icon={<UserRound />}
            onClick={() => onRoleChange("CUSTOMER")}
          />
          <RoleCard
            selected={role === "PROVIDER"}
            title="Nhà cung cấp"
            description="Cung cấp dịch vụ"
            icon={<Building2 />}
            onClick={() => onRoleChange("PROVIDER")}
          />
        </div>
      </fieldset>

      <RegistrationIdentityFields
        form={form}
        fieldErrors={fieldErrors}
        onUpdate={onUpdate}
        onFieldError={onFieldError}
        onClearFieldError={onClearFieldError}
      />
      {role === "CUSTOMER" ? (
        <FormField
          htmlFor="address"
          label="Địa chỉ mặc định để đặt lịch"
          error={fieldErrors.address}
        >
          <Input
            id="address"
            name="address"
            required
            maxLength={500}
            placeholder="Số nhà, đường, quận/huyện"
            icon={<MapPin />}
            invalid={Boolean(fieldErrors.address)}
            value={form.address}
            onInvalid={(event) => onFieldError(event, "Địa chỉ mặc định")}
            onInput={() => onClearFieldError("address")}
            onChange={(event) => onUpdate("address", event.target.value)}
          />
        </FormField>
      ) : (
        <RegistrationProviderFields {...fields} />
      )}
    </>
  );
}
