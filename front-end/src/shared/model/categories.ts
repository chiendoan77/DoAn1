import { apiRequest } from "@/lib/api";
import type { ServiceCategory } from "@/shared/model/catalog-types";

export function getCategories() {
  return apiRequest<ServiceCategory[]>("catalog/categories");
}
