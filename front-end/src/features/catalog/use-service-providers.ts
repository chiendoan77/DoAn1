"use client";

import { useEffect, useMemo, useState } from "react";
import type { PageResult, Provider } from "@/lib/api";
import { apiRequest } from "@/lib/api";

type Props = {
  service: string;
  page: number;
  search: string;
  minimumRating: string;
  sort: string;
};

export function useServiceProviders({
  service,
  page,
  search,
  minimumRating,
  sort,
}: Props) {
  const [providerResult, setProviderResult] = useState<PageResult<Provider> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    void Promise.resolve().then(() => {
      if (!active) return;
      setLoading(true);
      setError("");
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
      return apiRequest<PageResult<Provider>>(endpoint)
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
    if (sort === "rating") return [...filtered].sort((a, b) => b.rating - a.rating);
    if (sort === "reviews") return [...filtered].sort((a, b) => b.reviewCount - a.reviewCount);
    return [...filtered].sort((a, b) => a.fullName.localeCompare(b.fullName, "vi"));
  }, [providerResult, sort]);

  return { providerResult, providers, loading, error };
}
