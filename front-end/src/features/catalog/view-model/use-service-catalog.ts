import { useCallback, useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { useSearchParams } from "next/navigation";
import type { Provider } from "@/shared/model/profile-types";
import type {
  ServiceCategory,
  ServicePackage,
} from "@/shared/model/catalog-types";
import { useToast } from "@/shared/ui/toast";
import { useSession } from "@/shared/state/session";
import { useServiceProviders } from "./use-service-providers";
import { getCustomerProfile } from "@/shared/model/profiles";
import { listProviderPackages, createBooking } from "../model/service-catalog";
import { vietnamInputValue } from "@/shared/utils/booking-time";

function minimumDateTime() {
  return vietnamInputValue(new Date(Date.now() + 60 * 60 * 1000));
}

export function useServiceCatalog(category: ServiceCategory) {
  const searchParams = useSearchParams();
  const toast = useToast();
  const { account, loading: sessionLoading, refresh } = useSession();
  const service = category.id;
  const servicePath = `/services/${encodeURIComponent(service)}`;
  const [providerPage, setProviderPage] = useState(0);
  const [packages, setPackages] = useState<ServicePackage[]>([]);
  const [packagesLoading, setPackagesLoading] = useState(true);
  const [packagesError, setPackagesError] = useState("");
  const [search, setSearch] = useState(searchParams.get("q") ?? "");
  const [submittedSearch, setSubmittedSearch] = useState(
    searchParams.get("q") ?? "",
  );
  const [minimumRating, setMinimumRating] = useState("");
  const [submittedMinimumRating, setSubmittedMinimumRating] = useState("");
  const [sort, setSort] = useState("rating");
  const [selectedProvider, setSelectedProvider] = useState<Provider | null>(
    null,
  );
  const [selectedPackage, setSelectedPackage] = useState<ServicePackage | null>(
    null,
  );
  const [scheduledAt, setScheduledAt] = useState("");
  const [address, setAddress] = useState("");
  const [description, setDescription] = useState("");
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [authPromptOpen, setAuthPromptOpen] = useState(false);
  const [bookingError, setBookingError] = useState("");
  const [bookingSubmitting, setBookingSubmitting] = useState(false);
  const { providerResult, providers, loading, error } = useServiceProviders({
    service,
    page: providerPage,
    search: submittedSearch,
    minimumRating: submittedMinimumRating,
    sort,
  });

  const closeBooking = useCallback(() => {
    setSelectedProvider(null);
    setSelectedPackage(null);
    setScheduledAt("");
    setAddress("");
    setDescription("");
    setConfirmOpen(false);
  }, []);

  useEffect(() => {
    let active = true;
    const providerId = selectedProvider?.id;
    void Promise.resolve().then(() => {
      if (!active) return;
      if (!providerId) {
        setPackages([]);
        setPackagesLoading(false);
        setPackagesError("");
        return;
      }
      setPackagesLoading(true);
      setPackagesError("");
      return listProviderPackages(service, providerId)
        .then((result) => {
          if (active) setPackages(result.content);
        })
        .catch((cause: Error) => {
          if (active) setPackagesError(cause.message);
        })
        .finally(() => {
          if (active) setPackagesLoading(false);
        });
    });
    return () => {
      active = false;
    };
  }, [service, selectedProvider?.id]);

  const visiblePackages = useMemo(
    () => packages.filter((item) => item.providerId === selectedProvider?.id),
    [packages, selectedProvider],
  );

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setProviderPage(0);
    setSubmittedSearch(search.trim());
    setSubmittedMinimumRating(minimumRating);
  }

  async function confirmBooking() {
    if (!selectedProvider || !selectedPackage || !scheduledAt) return;
    setBookingSubmitting(true);
    setBookingError("");
    try {
      const booking = await createBooking(
        selectedPackage,
        scheduledAt,
        address,
        description,
      );
      toast.success(
        booking.status === "PENDING_ADMIN_REVIEW"
          ? "Lịch hẹn đang chờ quản trị viên duyệt trước khi chuyển tới nhà cung cấp."
          : "Đã gửi yêu cầu đặt lịch.",
      );
      closeBooking();
    } catch (cause) {
      setConfirmOpen(false);
      setBookingError(
        cause instanceof Error ? cause.message : "Không thể tạo lịch hẹn.",
      );
    } finally {
      setBookingSubmitting(false);
    }
  }

  async function chooseProvider(provider: Provider) {
    const currentAccount = sessionLoading ? await refresh() : account;
    if (!currentAccount) {
      setAuthPromptOpen(true);
      return;
    }

    closeBooking();
    setSelectedProvider(provider);
    setBookingError("");
    try {
      const profile = await getCustomerProfile().catch(() => null);
      setAddress(profile?.defaultAddress ?? "");
    } catch (cause) {
      setBookingError(
        cause instanceof Error
          ? cause.message
          : "Không tải được hồ sơ khách hàng.",
      );
    }
  }

  function chooseProviderFromListing(provider: Provider) {
    if (selectedProvider?.id === provider.id) {
      closeBooking();
      return;
    }
    void chooseProvider(provider);
  }

  const bookingComplete = Boolean(
    selectedProvider &&
    selectedPackage &&
    scheduledAt &&
    address.trim() &&
    description.trim(),
  );

  function prepareBooking(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!bookingComplete) {
      setBookingError(
        "Vui lòng chọn gói và nhập đầy đủ thời gian, địa chỉ và mô tả công việc.",
      );
      return;
    }
    setBookingError("");
    setConfirmOpen(true);
  }

  function choosePackage(item: ServicePackage) {
    if (!selectedProvider || item.providerId !== selectedProvider.id) return;
    setSelectedPackage(item);
    setBookingError("");
  }

  function resetFilters() {
    setSearch("");
    setSubmittedSearch("");
    setMinimumRating("");
    setSubmittedMinimumRating("");
    setProviderPage(0);
    setSort("rating");
  }

  return {
    servicePath,
    providerPage,
    providerResult,
    providers,
    loading,
    error,
    search,
    minimumRating,
    sort,
    selectedProvider,
    selectedPackage,
    visiblePackages,
    packagesLoading,
    packagesError,
    scheduledAt,
    minimumScheduledAt: selectedProvider ? minimumDateTime() : undefined,
    bookingComplete,
    address,
    description,
    confirmOpen,
    authPromptOpen,
    bookingError,
    bookingSubmitting,
    setProviderPage,
    setSearch,
    setMinimumRating,
    setSort,
    setScheduledAt,
    setAddress,
    setDescription,
    setConfirmOpen,
    setAuthPromptOpen,
    submitSearch,
    resetFilters,
    chooseProviderFromListing,
    closeBooking,
    prepareBooking,
    choosePackage,
    confirmBooking,
  };
}
