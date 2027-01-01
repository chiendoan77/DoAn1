import type { OwnProviderProfile } from "@/shared/model/profile-types";
import { apiRequest } from "@/lib/client/api";
import type { ProfileFormData } from "./provider-profile-types";

export function requestCategories(additionalCategoryIds: string[]) {
  return apiRequest<OwnProviderProfile>("provider/profile/categories", {
    method: "POST",
    body: JSON.stringify({ categoryIds: additionalCategoryIds }),
  });
}

export function removeCategory(categoryId: string) {
  return apiRequest<void>(
    `provider/profile/categories/${encodeURIComponent(categoryId)}`,
    { method: "DELETE" },
  );
}

export function updateProfile(formData: ProfileFormData) {
  return apiRequest<OwnProviderProfile>("provider/profile", {
    method: "PUT",
    body: JSON.stringify(formData),
  });
}

export function submitApplication(formData: ProfileFormData) {
  return apiRequest<OwnProviderProfile>("provider/applications", {
    method: "POST",
    body: JSON.stringify(formData),
  });
}
