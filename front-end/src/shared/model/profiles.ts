import { apiRequest, uploadProfileImage, type CustomerProfile, type OwnProviderProfile } from "@/lib/api";

export function getCustomerProfile() {
  return apiRequest<CustomerProfile>("customer/profile");
}

export function getProviderProfile() {
  return apiRequest<OwnProviderProfile>("provider/profile");
}

export function uploadProviderImage(imageFile: File) {
  return uploadProfileImage("provider/profile/image", imageFile);
}
