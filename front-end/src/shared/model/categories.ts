import { apiRequest } from "@/lib/client/api";
import type { ServiceCategory } from "@/shared/model/catalog-types";

let pending: Promise<ServiceCategory[]> | undefined;

export function getCategories() {
  pending ??= apiRequest<ServiceCategory[]>("catalog/categories").finally(() => {
    pending = undefined;
  });
  return pending;
}
