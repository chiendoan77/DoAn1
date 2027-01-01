import {
  apiRequest,
  profileImageValidationError,
  uploadProfileImage,
} from "@/lib/client/api";
import type { ProfileImageUploadResponse } from "@/shared/model/profile-types";

export type ProviderForm = {
  identityAccountId: string;
  fullName: string;
  categoryIds: string[];
  address: string;
  description: string;
};

export function validate(
  form: ProviderForm,
  imageFile: File | null,
): Partial<Record<keyof ProviderForm | "imageFile", string>> {
  const errors: Partial<Record<keyof ProviderForm | "imageFile", string>> = {};
  if (!form.identityAccountId)
    errors.identityAccountId = "Hãy chọn tài khoản nhà cung cấp.";
  if (!form.fullName.trim())
    errors.fullName = "Tên nhà cung cấp không được để trống.";
  else if (form.fullName.trim().length > 120)
    errors.fullName = "Tên tối đa 120 ký tự.";
  if (!form.categoryIds.length)
    errors.categoryIds = "Chọn ít nhất một danh mục.";
  if (!form.address.trim()) errors.address = "Địa chỉ không được để trống.";
  else if (form.address.trim().length > 500)
    errors.address = "Địa chỉ tối đa 500 ký tự.";
  if (!imageFile) errors.imageFile = "Hãy chọn ảnh hồ sơ nhà cung cấp.";
  else {
    const imageError = profileImageValidationError(imageFile);
    if (imageError) errors.imageFile = imageError;
  }
  if (!form.description.trim())
    errors.description = "Mô tả không được để trống.";
  else if (form.description.trim().length > 1000)
    errors.description = "Mô tả tối đa 1000 ký tự.";
  return errors;
}

export function uploadImage(form: ProviderForm, imageFile: File) {
  return uploadProfileImage(
    `admin/providers/${encodeURIComponent(form.identityAccountId)}/image`,
    imageFile,
  );
}

export function createProvider(
  form: ProviderForm,
  uploadedImage: ProfileImageUploadResponse,
) {
  return apiRequest("admin/providers", {
    method: "POST",
    body: JSON.stringify({
      ...form,
      fullName: form.fullName.trim(),
      address: form.address.trim(),
      imageUrl: uploadedImage.imageUrl,
      description: form.description.trim(),
    }),
  });
}
