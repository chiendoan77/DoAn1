import { useState } from "react";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { useAdminProviders } from "./use-admin-providers";

export function useProviderDirectoryViewModel() {
  const admin = useAdminProviders();
  const [pendingSearch, setPendingSearch] = useState("");
  const [providerSearch, setProviderSearch] = useState("");
  const [requestSearch, setRequestSearch] = useState("");
  const categoryNames = (categoryIds: string[]) =>
    categoryIds
      .map(
        (categoryId) =>
          admin.categories.find((category) => category.id === categoryId)
            ?.name ?? categoryId,
      )
      .join(" · ");
  const filteredPendingProviders = admin.pendingProviders.filter((provider) =>
    matchesAdminSearch(
      pendingSearch,
      provider.fullName,
      provider.address,
      provider.description,
      categoryNames(provider.categoryIds),
    ),
  );
  const filteredProviders = (admin.providerPage?.content ?? []).filter(
    (provider) =>
      matchesAdminSearch(
        providerSearch,
        provider.fullName,
        provider.address,
        provider.status,
        provider.suspended ? "đang tạm khóa" : "đang hoạt động",
        categoryNames(provider.categoryIds),
      ),
  );
  const filteredCategoryRequests = (
    admin.categoryRequests?.content ?? []
  ).filter((request) =>
    matchesAdminSearch(
      requestSearch,
      request.providerName,
      request.categoryId,
      admin.categories.find((category) => category.id === request.categoryId)
        ?.name,
      request.status,
      request.rejectionReason,
      request.requestedAt,
    ),
  );

  return {
    admin,
    pendingSearch,
    setPendingSearch,
    providerSearch,
    setProviderSearch,
    requestSearch,
    setRequestSearch,
    categoryNames,
    filteredPendingProviders,
    filteredProviders,
    filteredCategoryRequests,
  };
}
