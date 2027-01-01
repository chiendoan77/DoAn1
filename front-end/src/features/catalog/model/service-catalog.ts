import { vietnamInputToIso } from "@/shared/utils/booking-time";
import type { Booking } from "@/shared/model/booking-types";
import type { PageResult } from "@/shared/model/api-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { apiRequest } from "@/lib/client/api";

export function listProviderPackages(service: string, providerId: string) {
  return apiRequest<PageResult<ServicePackage>>(
    `catalog/packages?categoryId=${encodeURIComponent(service)}&providerId=${encodeURIComponent(providerId)}&page=0&size=100&sort=price&direction=ASC`,
  );
}

export function createBooking(
  selectedPackage: ServicePackage,
  scheduledAt: string,
  address: string,
  description: string,
) {
  return apiRequest<Booking>("bookings", {
    method: "POST",
    body: JSON.stringify({
      packageId: selectedPackage.id,
      scheduledAt: vietnamInputToIso(scheduledAt),
      address: address.trim(),
      description: description.trim().slice(0, 1000),
    }),
  });
}
