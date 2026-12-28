import { useEffect, useState } from "react";
import type { Provider } from "@/shared/model/profile-types";
import type { ServicePackage } from "@/shared/model/catalog-types";
import { useCategories } from "@/shared/view-model/use-categories";
import { getProvider, getCategoryPackages } from "../model/provider-detail";

export function useProviderDetailViewModel(providerId: string) {
  const { categories } = useCategories();
  const [provider, setProvider] = useState<Provider | null>(null);
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const result = await getProvider(providerId);
        if (!active) return;
        setProvider(result);
        const packagePages = await Promise.all(
          result.categoryIds.map((categoryId) =>
            getCategoryPackages(categoryId).catch(() => null),
          ),
        );
        if (active) {
          const unique = new Map<string, ServicePackage>();
          packagePages.forEach((page) =>
            page?.content.forEach((item) => {
              if (item.providerId === providerId) unique.set(item.id, item);
            }),
          );
          setPackages([...unique.values()]);
        }
      } catch (cause) {
        if (active)
          setError(
            cause instanceof Error
              ? cause.message
              : "Không tải được nhà cung cấp.",
          );
      } finally {
        if (active) setLoading(false);
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [providerId]);

  return { categories, provider, packages, loading, error };
}
