import { useEffect, useMemo, useState } from "react";
import type { PageResult } from "@/shared/model/api-types";
import type { Provider } from "@/shared/model/profile-types";
import {
  findProviders,
  type ProviderFilters,
} from "../model/service-providers";

export function useServiceProviders({
  service,
  page,
  search,
  minimumRating,
  sort,
}: ProviderFilters) {
  const [providerResult, setProviderResult] =
    useState<PageResult<Provider> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (!active) return;
      setLoading(true);
      setError("");
      return findProviders({ service, page, search, minimumRating, sort })
        .then((result) => {
          if (active) setProviderResult(result);
        })
        .catch((cause: Error) => {
          if (active) setError(cause.message);
        })
        .finally(() => {
          if (active) setLoading(false);
        });
    });
    return () => {
      active = false;
    };
  }, [service, page, search, minimumRating, sort]);

  const providers = useMemo(() => {
    const filtered = providerResult?.content ?? [];
    if (sort === "rating")
      return [...filtered].sort((a, b) => b.rating - a.rating);
    if (sort === "reviews")
      return [...filtered].sort((a, b) => b.reviewCount - a.reviewCount);
    return [...filtered].sort((a, b) =>
      a.fullName.localeCompare(b.fullName, "vi"),
    );
  }, [providerResult, sort]);

  return { providerResult, providers, loading, error };
}
