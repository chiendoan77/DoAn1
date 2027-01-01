import type { AdminAccount } from "@/features/admin/model/admin-types";
import type { PageResult } from "@/shared/model/api-types";
import { apiRequest } from "@/lib/client/api";

export function listAccounts(page: number, pageSize: number) {
  return apiRequest<PageResult<AdminAccount>>(
    `admin/users?page=${page}&size=${pageSize}`,
  );
}

export function updateAccountStatus(
  target: AdminAccount,
  status: AdminAccount["status"],
  reason: string,
) {
  return apiRequest<void>(`admin/users/${target.id}/status`, {
    method: "PATCH",
    body: JSON.stringify({ status, reason }),
  });
}
