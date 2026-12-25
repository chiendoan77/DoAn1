import { vietnamInputToIso } from "@/shared/lib/booking-time";
import type { Booking, PageResult, ServicePackage } from "@/lib/api";
import { apiRequest } from "@/lib/api";

export function listProviderPackages(service: string, providerId: string) {
  return apiRequest<PageResult<ServicePackage>>(
    `catalog/packages?categoryId=${encodeURIComponent(service)}&providerId=${encodeURIComponent(providerId)}&page=0&size=100&sort=price&direction=ASC`,
  );
}

export function createBooking(selectedPackage: ServicePackage, scheduledAt: string, address: string, description: string) {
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
