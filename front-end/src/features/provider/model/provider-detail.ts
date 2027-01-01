import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { apiRequest } from "@/lib/client/api";

export function getProvider(providerId: string) {
  return apiRequest<Provider>(`services/providers/${providerId}`);
}

export function getCategoryPackages(categoryId: string) {
  return apiRequest<PageResult<ServicePackage>>(
    `catalog/packages?categoryId=${encodeURIComponent(categoryId)}&page=0&size=100&sort=createdAt&direction=DESC`,
  );
}
