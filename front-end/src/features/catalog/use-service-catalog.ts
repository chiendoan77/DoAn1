"use client";

import { vietnamInputToIso } from "@/shared/lib/booking-time";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { FormEvent } from "react";
import { useSearchParams } from "next/navigation";
import type {
  Booking,
  CustomerProfile,
  PageResult,
  Provider,
  ServiceCategory,
  ServicePackage,
} from "@/lib/api";
import { apiRequest } from "@/lib/api";
import { useToast } from "@/shared/ui/toast";
import { useSession } from "@/shared/state/session";
import { useServiceProviders } from "./use-service-providers";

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
  const [submittedSearch, setSubmittedSearch] = useState(searchParams.get("q") ?? "");
  const [minimumRating, setMinimumRating] = useState("");
  const [submittedMinimumRating, setSubmittedMinimumRating] = useState("");
  const [sort, setSort] = useState("rating");
  const [selectedProvider, setSelectedProvider] = useState<Provider | null>(null);
  const [selectedPackage, setSelectedPackage] = useState<ServicePackage | null>(null);
  const [scheduledAt, setScheduledAt] = useState("");
  const [address, setAddress] = useState("");
  const [description, setDescription] = useState("");
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [authPromptOpen, setAuthPromptOpen] = useState(false);
  const [bookingError, setBookingError] = useState("");
  const [bookingSubmitting, setBookingSubmitting] = useState(false);
  const bookingDialogRef = useRef<HTMLElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const bookingOpen = Boolean(selectedProvider);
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
      return apiRequest<PageResult<ServicePackage>>(
        `catalog/packages?categoryId=${encodeURIComponent(service)}&providerId=${encodeURIComponent(providerId)}&page=0&size=100&sort=price&direction=ASC`,
      )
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

  useEffect(() => {
    if (!bookingOpen) return;
    const previousOverflow = document.body.style.overflow;
    const previouslyFocused =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    document.body.style.overflow = "hidden";
    closeButtonRef.current?.focus();

    function trapFocus(event: KeyboardEvent) {
      if (event.key === "Escape" && !confirmOpen) {
        event.preventDefault();
        closeBooking();
        return;
      }
      if (event.key !== "Tab" || confirmOpen) return;

      const focusable = bookingDialogRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), input:not([disabled]), textarea:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])',
      );
      if (!focusable?.length) {
        event.preventDefault();
        bookingDialogRef.current?.focus();
        return;
      }

      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    window.addEventListener("keydown", trapFocus);
    return () => {
      window.removeEventListener("keydown", trapFocus);
      document.body.style.overflow = previousOverflow;
      previouslyFocused?.focus();
    };
  }, [bookingOpen, closeBooking, confirmOpen]);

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
      const booking = await apiRequest<Booking>("bookings", {
        method: "POST",
        body: JSON.stringify({
          packageId: selectedPackage.id,
          scheduledAt: vietnamInputToIso(scheduledAt),
          address: address.trim(),
          description: description.trim().slice(0, 1000),
        }),
      });
      toast.success(
        booking.status === "PENDING_ADMIN_REVIEW"
          ? "Lịch hẹn đang chờ quản trị viên duyệt trước khi chuyển tới nhà cung cấp."
          : "Đã gửi yêu cầu đặt lịch.",
      );
      closeBooking();
    } catch (cause) {
      setBookingError(cause instanceof Error ? cause.message : "Không thể tạo lịch hẹn.");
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
      const profile = await apiRequest<CustomerProfile>("customer/profile").catch(() => null);
      setAddress(profile?.defaultAddress ?? "");
    } catch (cause) {
      setBookingError(
        cause instanceof Error ? cause.message : "Không tải được hồ sơ khách hàng.",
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

  function prepareBooking(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (
      !selectedProvider ||
      !selectedPackage ||
      !scheduledAt ||
      !address.trim() ||
      !description.trim()
    ) {
      setBookingError("Vui lòng chọn gói và nhập đầy đủ thời gian, địa chỉ và mô tả công việc.");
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
    address,
    description,
    confirmOpen,
    authPromptOpen,
    bookingError,
    bookingSubmitting,
    bookingDialogRef,
    closeButtonRef,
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
