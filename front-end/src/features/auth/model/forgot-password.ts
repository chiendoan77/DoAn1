import { apiRequest } from "@/lib/api";

export function requestReset(email: string) {
  return apiRequest<{ message: string }>("auth/forgot-password", {
    method: "POST",
    body: JSON.stringify({ identifier: email.trim() }),
  });
}
