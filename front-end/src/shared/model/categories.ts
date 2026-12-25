import { apiRequest, type ServiceCategory } from "@/lib/api";

export function getCategories() {
  return apiRequest<ServiceCategory[]>("catalog/categories");
}
