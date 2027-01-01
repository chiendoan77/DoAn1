import { apiRequest } from "@/lib/client/api";
import type { Account } from "@/shared/model/account-types";

export async function hasSessionCookies() {
  const response = await fetch("/api/session", { cache: "no-store" });
  if (!response.ok) {
    throw new Error("Không thể kiểm tra phiên đăng nhập.");
  }
  const status: unknown = await response.json();
  if (
    !status ||
    typeof status !== "object" ||
    !("hasSession" in status) ||
    typeof status.hasSession !== "boolean"
  ) {
    throw new Error("Phản hồi trạng thái phiên không hợp lệ.");
  }
  return status.hasSession;
}

export function deleteSession() {
  return fetch("/api/session", { method: "DELETE" });
}

export function getCurrentAccount() {
  return apiRequest<Account>("me");
}
