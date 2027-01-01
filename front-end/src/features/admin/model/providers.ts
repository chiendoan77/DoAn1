import type {
  AdminAccount,
  AdminProvider,
  CategoryRequest,
} from "@/features/admin/model/admin-types";
import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import { apiRequest } from "@/lib/client/api";
import { listAccounts } from "./accounts";

export async function fetchAllAccounts(): Promise<AdminAccount[]> {
  const accounts: AdminAccount[] = [];
  for (let page = 0; ; page += 1) {
    const result = await listAccounts(page, 100);
    accounts.push(...result.content);
    if (result.content.length === 0 || page + 1 >= result.totalPages)
      return accounts;
  }
}

export function listPendingProviders() {
  return apiRequest<Provider[]>("admin/providers/pending");
}

export function listProviders(page: number, pageSize: number) {
  return apiRequest<PageResult<AdminProvider>>(
    `admin/providers?page=${page}&size=${pageSize}`,
  );
}

export function listCategoryRequests(
  requestStatusFilter: string,
  requestPage: number,
  pageSize: number,
) {
  return apiRequest<PageResult<CategoryRequest>>(
    `admin/providers/category-requests?status=${requestStatusFilter}&page=${requestPage}&size=${pageSize}`,
  );
}

export function reviewProvider(
  provider: Provider,
  approved: boolean,
  reason?: string,
) {
  return apiRequest<Provider>(`admin/providers/${provider.id}/approval`, {
    method: "PATCH",
    body: JSON.stringify({ approved, reason: reason?.trim() || undefined }),
  });
}

export function suspendProvider(
  suspensionTarget: AdminProvider,
  suspended: boolean,
) {
  return apiRequest<void>(`admin/providers/${suspensionTarget.id}/suspension`, {
    method: "PATCH",
    body: JSON.stringify({ suspended }),
  });
}

export function reviewCategoryRequest(
  request: CategoryRequest,
  decision: "APPROVE" | "REJECT",
  reason?: string,
) {
  return apiRequest(
    `admin/providers/${request.providerId}/categories/${encodeURIComponent(request.categoryId)}/approval`,
    {
      method: "PATCH",
      body: JSON.stringify({
        decision,
        reason: decision === "REJECT" ? reason?.trim() : undefined,
      }),
    },
  );
}
