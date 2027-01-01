import { FormEvent, useState } from "react";
import type { AdminAccount } from "@/features/admin/model/admin-types";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { profileImageValidationError } from "@/lib/client/api";
import { useProfileImageFile } from "@/shared/hooks/use-profile-image-file";
import {
  errorMessage,
  requestFieldErrors,
  requestStatus,
} from "../model/admin-request";
import {
  type ProviderForm,
  validate,
  uploadImage,
  createProvider,
} from "../model/create-provider";

const emptyForm: ProviderForm = {
  identityAccountId: "",
  fullName: "",
  categoryIds: [],
  address: "",
  description: "",
};

export type AdminCreateProviderFormProps = {
  accounts: AdminAccount[];
  categories: ServiceCategory[];
  onCreated: () => void;
  onUnauthorized: () => void;
  onForbidden: () => void;
};

const apiFieldNames: Record<string, keyof ProviderForm | "imageFile"> = {
  identityAccountId: "identityAccountId",
  fullName: "fullName",
  categoryIds: "categoryIds",
  address: "address",
  imageUrl: "imageFile",
  description: "description",
};

export function useAdminCreateProviderFormViewModel({
  onCreated,
  onUnauthorized,
  onForbidden,
}: AdminCreateProviderFormProps) {
  const [form, setForm] = useState(emptyForm);
  const [errors, setErrors] = useState<
    Partial<Record<keyof ProviderForm | "imageFile", string>>
  >({});
  const [formError, setFormError] = useState("");
  const [busy, setBusy] = useState(false);
  const { file: imageFile, previewUrl, selectFile } = useProfileImageFile();

  function update<K extends keyof ProviderForm>(
    key: K,
    value: ProviderForm[K],
  ) {
    setForm((current) => ({ ...current, [key]: value }));
    setErrors((current) => ({ ...current, [key]: undefined }));
    setFormError("");
  }

  function handleImageChange(selected: File | null) {
    const imageError = profileImageValidationError(selected);
    if (imageError) {
      selectFile(null);
      setErrors((current) => ({ ...current, imageFile: imageError }));
      return;
    }
    selectFile(selected);
    setErrors((current) => ({ ...current, imageFile: undefined }));
    setFormError("");
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const validationErrors = validate(form, imageFile);
    setErrors(validationErrors);
    setFormError("");
    if (Object.keys(validationErrors).length) return;
    if (!imageFile) return;

    setBusy(true);
    try {
      const uploadedImage = await uploadImage(form, imageFile);
      await createProvider(form, uploadedImage);
      setForm(emptyForm);
      selectFile(null);
      onCreated();
    } catch (cause) {
      const status = requestStatus(cause);
      if (status === 401) onUnauthorized();
      else if (status === 403) onForbidden();
      const fieldErrors = Object.fromEntries(
        Object.entries(requestFieldErrors(cause)).flatMap(([field, message]) =>
          apiFieldNames[field] ? [[apiFieldNames[field], message]] : [],
        ),
      );
      if (Object.keys(fieldErrors).length) setErrors(fieldErrors);
      setFormError(errorMessage(cause, "Không tạo được hồ sơ nhà cung cấp."));
    } finally {
      setBusy(false);
    }
  }

  return {
    form,
    errors,
    formError,
    busy,
    previewUrl,
    selectAccount(id: string) {
      update("identityAccountId", id);
      selectFile(null);
      setErrors((current) => ({ ...current, imageFile: undefined }));
    },
    update,
    handleImageChange,
    submit,
  };
}
