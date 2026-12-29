import type { Account } from "@/shared/model/account-types";

export function homeForRole(role: Account["role"]) {
  if (role === "ADMIN") return "/admin/providers";
  if (role === "PROVIDER") return "/provider-dashboard/packages";
  return "/";
}
