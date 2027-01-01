import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { Booking } from "@/shared/model/booking-types";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import {
  type ReviewContext,
  listBookings,
  reviewBooking,
  getReviewContext,
} from "../model/bookings";

const PAGE_SIZE = 20;

export function useAdminBookingsViewModel() {
  const router = useRouter();
  const [items, setItems] = useState<Booking[]>([]);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reviewingId, setReviewingId] = useState<string | null>(null);
  const [reviewContext, setReviewContext] = useState<ReviewContext | null>(
    null,
  );
  const [reviewContextLoading, setReviewContextLoading] = useState(false);
  const [confirmReject, setConfirmReject] = useState(false);

  const loadBookings = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/bookings");
        return;
      }
      setItems(await listBookings(page, status, PAGE_SIZE));
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được danh sách lịch hẹn.",
      );
    } finally {
      setLoading(false);
    }
  }, [page, router, status]);

  async function decideReview(decision: "APPROVE" | "REJECT") {
    if (!reviewContext) return;
    const bookingId = reviewContext.pendingBooking.id;
    setReviewingId(bookingId);
    setError("");
    try {
      await reviewBooking(bookingId, decision);
      await loadBookings();
      if (decision === "REJECT") setConfirmReject(false);
      setReviewContext(null);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không thể xử lý yêu cầu duyệt.",
      );
    } finally {
      setReviewingId(null);
    }
  }

  async function openReviewContext(bookingId: string) {
    setReviewContextLoading(true);
    setError("");
    try {
      setReviewContext(await getReviewContext(bookingId));
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không tải được ngữ cảnh duyệt booking.",
      );
    } finally {
      setReviewContextLoading(false);
    }
  }

  useEffect(() => {
    void Promise.resolve().then(loadBookings);
  }, [loadBookings]);

  const hasNextPage = items.length > PAGE_SIZE;
  const pageItems = items.slice(0, PAGE_SIZE);
  const filteredBookings = pageItems.filter((booking) =>
    matchesAdminSearch(
      search,
      booking.id,
      booking.customerName,
      booking.providerName,
      booking.packageName,
      booking.categoryName,
      booking.scheduledAt,
      booking.address,
      booking.status,
    ),
  );

  return {
    page,
    setPage,
    status,
    changeStatus(value: string) {
      setStatus(value);
      setPage(0);
    },
    search,
    setSearch,
    loading,
    error,
    reviewingId,
    reviewContext,
    setReviewContext,
    reviewContextLoading,
    confirmReject,
    setConfirmReject,
    decideReview,
    openReviewContext,
    hasNextPage,
    pageItems,
    filteredBookings,
  };
}
