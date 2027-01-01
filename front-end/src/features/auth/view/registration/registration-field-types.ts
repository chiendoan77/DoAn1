import type { FormEvent } from "react";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import type { AuthFormData, AuthRole } from "@/features/auth/model/auth-form-types";

export type RegistrationIdentityProps = {
  form: AuthFormData;
  fieldErrors: Record<string, string>;
  onUpdate: (field: keyof AuthFormData, value: string) => void;
  onFieldError: (
    event: FormEvent<HTMLInputElement | HTMLTextAreaElement>,
    fieldName: string,
  ) => void;
  onClearFieldError: (fieldName: string) => void;
};

export type RegistrationFieldsProps = RegistrationIdentityProps & {
  role: AuthRole;
  categories: ServiceCategory[];
  categoriesLoading: boolean;
  categoriesError: string;
  previewUrl: string | null;
  onRoleChange: (role: AuthRole) => void;
  onToggleCategory: (categoryId: string) => void;
  onImageChange: (file: File | null) => void;
};
