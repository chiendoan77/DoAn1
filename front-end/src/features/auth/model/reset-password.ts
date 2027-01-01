import { apiRequest } from "@/lib/client/api";

export function resetPassword(token: string, password: string) {
  return apiRequest<void>("auth/reset-password", {
    method: "POST",
    body: JSON.stringify({ token, newPassword: password }),
  });
}
