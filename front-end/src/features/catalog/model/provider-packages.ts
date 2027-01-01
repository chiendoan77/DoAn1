import type { PageResult } from "@/shared/model/api-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { apiRequest } from "@/lib/client/api";

export type PackageForm = {
  categoryId: string;
  name: string;
  description: string;
  price: string;
  durationMinutes: string;
};

export function listMyPackages() {
  return apiRequest<PageResult<ServicePackage>>(
    "provider/packages/my?page=0&size=100",
  );
}

export function savePackage(
  form: PackageForm,
  providerPhone: string,
  editing: ServicePackage | null,
) {
  const body = JSON.stringify({
    ...form,
    providerPhone,
    price: Number(form.price),
    durationMinutes: Number(form.durationMinutes),
    ...(editing ? { expectedVersion: editing.version } : {}),
  });
  return apiRequest<ServicePackage>(
    editing ? `provider/packages/${editing.id}` : "provider/packages",
    {
      method: editing ? "PUT" : "POST",
      body,
    },
  );
}

export function submitPackage(servicePackage: ServicePackage) {
  return apiRequest<ServicePackage>(
    `provider/packages/${servicePackage.id}/submit`,
    {
      method: "POST",
      body: JSON.stringify({ expectedVersion: servicePackage.version }),
    },
  );
}

export function archivePackageRequest(servicePackage: ServicePackage) {
  return apiRequest<void>(
    `provider/packages/${servicePackage.id}?expectedVersion=${servicePackage.version}`,
    { method: "DELETE" },
  );
}
