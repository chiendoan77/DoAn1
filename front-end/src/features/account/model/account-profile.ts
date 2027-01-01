import type { CustomerProfile } from "@/shared/model/profile-types";
import { apiRequest, uploadProfileImage } from "@/lib/client/api";

export function uploadAvatar(imageFile: File) {
  return uploadProfileImage("customer/profile/avatar", imageFile);
}

export function updateProfile(
  profile: CustomerProfile,
  avatarUrl: string | null,
) {
  return apiRequest<CustomerProfile>("customer/profile", {
    method: "PUT",
    body: JSON.stringify({ ...profile, avatarUrl }),
  });
}
