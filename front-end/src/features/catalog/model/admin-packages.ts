import type { PackageApproval } from "@/features/catalog/model/package-approval";
import type { PageResult } from "@/shared/model/api-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { apiRequest } from "@/lib/client/api";

export function listPackages(allPackages: boolean) {
  const path = allPackages
    ? "admin/packages?page=0&size=100&sort=createdAt&direction=DESC"
    : "admin/packages/pending?page=0&size=100";
  return apiRequest<PageResult<ServicePackage>>(path);
}

export function approvePackageRequest(servicePackage: ServicePackage) {
  return apiRequest<ServicePackage>(
    `admin/packages/${servicePackage.id}/approve`,
    {
      method: "POST",
      body: JSON.stringify({ expectedVersion: servicePackage.version }),
    },
  );
}

export function rejectPackageRequest(
  servicePackage: ServicePackage,
  reason: string,
) {
  return apiRequest<ServicePackage>(
    `admin/packages/${servicePackage.id}/reject`,
    {
      method: "POST",
      headers: { "If-Match": String(servicePackage.version) },
      body: JSON.stringify({ reason }),
    },
  );
}

export function deactivatePackageRequest(servicePackage: ServicePackage) {
  return apiRequest<ServicePackage>(
    `admin/packages/${servicePackage.id}/deactivate`,
    {
      method: "POST",
      body: JSON.stringify({ expectedVersion: servicePackage.version }),
    },
  );
}

export function getPackageHistory(packageId: string) {
  return apiRequest<PackageApproval[]>(
    `admin/packages/${encodeURIComponent(packageId)}/history`,
  );
}
