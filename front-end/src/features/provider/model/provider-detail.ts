import { PageResult, Provider, ServicePackage, apiRequest } from "@/lib/api";

export function getProvider(providerId: string) {
  return apiRequest<Provider>(`services/providers/${providerId}`);
}

export function getCategoryPackages(categoryId: string) {
  return apiRequest<PageResult<ServicePackage>>(
    `catalog/packages?categoryId=${encodeURIComponent(categoryId)}&page=0&size=100&sort=createdAt&direction=DESC`,
  );
}
