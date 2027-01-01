import { apiRequest, uploadProfileImage } from "@/lib/client/api";
import type {
  CustomerProfile,
  OwnProviderProfile,
} from "@/shared/model/profile-types";

export function getCustomerProfile() {
  return apiRequest<CustomerProfile>("customer/profile");
}

export function getProviderProfile() {
  return apiRequest<OwnProviderProfile>("provider/profile");
}

export function uploadProviderImage(imageFile: File) {
  return uploadProfileImage("provider/profile/image", imageFile);
}
