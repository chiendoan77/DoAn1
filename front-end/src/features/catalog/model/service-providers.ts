import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import { apiRequest } from "@/lib/client/api";

export type ProviderFilters = {
  service: string;
  page: number;
  search: string;
  minimumRating: string;
  sort: string;
};

export function findProviders({
  service,
  page,
  search,
  minimumRating,
  sort,
}: ProviderFilters) {
  const query = new URLSearchParams({
    categoryId: service,
    page: String(page),
    limit: "12",
    sort,
  });
  if (search.trim()) query.set("q", search.trim());
  if (minimumRating) query.set("minRating", minimumRating);
  const endpoint =
    search.trim() || minimumRating || sort !== "rating"
      ? `services/providers/search?${query}`
      : `services/${service}/providers/page?page=${page}&limit=12`;
  return apiRequest<PageResult<Provider>>(endpoint);
}
