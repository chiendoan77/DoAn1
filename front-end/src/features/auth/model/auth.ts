import type { Account } from "@/shared/model/account-types";
import type {
  CustomerProfile,
  OwnProviderProfile,
  ProfileImageUploadResponse,
} from "@/shared/model/profile-types";
import { apiRequest } from "@/lib/client/api";
import type {
  AuthFormData,
  AuthRole,
} from "@/features/auth/model/auth-form-types";

export function loginAccount(form: AuthFormData) {
  return apiRequest<{ account: Account }>("auth/login", {
    method: "POST",
    body: JSON.stringify({
      identifier: form.email,
      password: form.password,
    }),
  });
}

export function applyAsProvider(
  form: AuthFormData,
  uploadedImage: ProfileImageUploadResponse,
) {
  return apiRequest<OwnProviderProfile>("provider/applications", {
    method: "POST",
    body: JSON.stringify({
      fullName: form.fullName,
      phoneNumber: form.phoneNumber,
      categoryIds: form.categoryIds,
      address: form.address,
      imageUrl: uploadedImage.imageUrl,
      description: form.description,
    }),
  });
}

export function createCustomerProfile(form: AuthFormData) {
  return apiRequest<CustomerProfile>("customer/profile", {
    method: "PUT",
    body: JSON.stringify({
      displayName: form.fullName,
      phoneNumber: form.phoneNumber,
      defaultAddress: form.address,
      avatarUrl: null,
    }),
  });
}

export function verifyCode(form: AuthFormData, verificationCode: string) {
  return apiRequest("auth/email-verification/verify", {
    method: "POST",
    body: JSON.stringify({ email: form.email, code: verificationCode }),
  });
}

export function resendCode(form: AuthFormData) {
  return apiRequest<{ message: string }>("auth/email-verification/resend", {
    method: "POST",
    body: JSON.stringify({ email: form.email }),
  });
}

export function registerAccount(form: AuthFormData, role: AuthRole) {
  return apiRequest<Account>("auth/register", {
    method: "POST",
    body: JSON.stringify({
      email: form.email,
      phoneNumber: form.phoneNumber,
      username: form.username,
      fullName: form.fullName,
      password: form.password,
      role,
    }),
  });
}
