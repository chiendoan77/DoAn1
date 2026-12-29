import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { Account } from "@/shared/model/account-types";
import type { Booking, Review } from "@/shared/model/booking-types";
import { useToast } from "@/shared/ui/toast";
import { getCurrentAccount } from "@/shared/model/session";
import {
  listBookings,
  listReviews,
  changeBookingStatus,
  cancelAppointment,
  saveReview,
} from "../model/history";

export function useHistoryViewModel() {
  const router = useRouter();
  const toast = useToast();
  const [account, setAccount] = useState<Account | null>(null);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [reviewingBookingId, setReviewingBookingId] = useState<string | null>(
    null,
  );
  const [reviewRating, setReviewRating] = useState("5");
  const [reviewComment, setReviewComment] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [bookingAction, setBookingAction] = useState<{
    bookingId: string;
    status: "ACCEPTED" | "REJECTED" | "COMPLETED";
    title: string;
    description: string;
  } | null>(null);
  const [cancelAction, setCancelAction] = useState<{
    bookingId: string;
    title: string;
    description: string;
  } | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [reviewBookingId, setReviewBookingId] = useState<string | null>(null);

  const loadHistory = useCallback(async () => {
    setError("");
    try {
      const current = await getCurrentAccount();
      setAccount(current);
      if (current.role === "ADMIN") {
        router.replace("/admin/providers");
        return;
      }
      const results = await listBookings();
      setBookings(results);
      setReviews(await listReviews());
    } catch (cause) {
      if (cause instanceof Error && cause.message.includes("đăng nhập")) {
        router.replace("/login?next=/history");
        return;
      }
      setError(
        cause instanceof Error ? cause.message : "Không tải được lịch sử.",
      );
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadHistory);
  }, [loadHistory]);

  async function updateBooking(
    bookingId: string,
    status: "ACCEPTED" | "REJECTED" | "COMPLETED",
  ) {
    setActionBusy(true);
    setError("");
    try {
      await changeBookingStatus(bookingId, status);
      toast.success(
        status === "COMPLETED"
          ? "Đã đánh dấu lịch hẹn hoàn thành."
          : status === "ACCEPTED"
            ? "Đã nhận lịch hẹn."
            : "Đã từ chối lịch hẹn.",
      );
      setBookingAction(null);
      await loadHistory();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Không cập nhật được lịch hẹn.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  async function cancelBooking(bookingId: string, reason?: string) {
    setActionBusy(true);
    setError("");
    try {
      await cancelAppointment(bookingId, reason);
      toast.success("Đã hủy lịch hẹn thành công.");
      setCancelAction(null);
      await loadHistory();
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "Không hủy được lịch hẹn.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  const reviewsByBooking = new Map(
    reviews.map((review) => [review.bookingId, review]),
  );

  function beginReview(bookingId: string) {
    const review = reviewsByBooking.get(bookingId);
    setReviewRating(String(review?.rating ?? 5));
    setReviewComment(review?.comment ?? "");
    setReviewingBookingId(bookingId);
  }

  async function submitReview(bookingId: string) {
    const review = reviewsByBooking.get(bookingId);
    setActionBusy(true);
    setError("");
    try {
      await saveReview(bookingId, reviewRating, reviewComment, review?.id);
      setReviewingBookingId(null);
      setReviewBookingId(null);
      toast.success(review ? "Đã cập nhật đánh giá." : "Đã gửi đánh giá.");
      await loadHistory();
    } catch (cause) {
      setReviewBookingId(null);
      setError(
        cause instanceof Error ? cause.message : "Không gửi được đánh giá.",
      );
    } finally {
      setActionBusy(false);
    }
  }

  const history = bookings.map((booking) => ({
    ...booking,
    canCustomerCancel:
      account?.role === "CUSTOMER" &&
      ["REQUESTED", "PENDING_ADMIN_REVIEW", "ACCEPTED"].includes(
        booking.status,
      ),
    review: reviewsByBooking.get(booking.id),
  }));

  return {
    account,
    bookings: history,
    reviewingBookingId,
    beginReview,
    cancelReview: () => setReviewingBookingId(null),
    editingReview: reviewBookingId !== null && reviewsByBooking.has(reviewBookingId),
    reviewRating,
    setReviewRating,
    reviewComment,
    setReviewComment,
    loading,
    error,
    bookingAction,
    setBookingAction,
    cancelAction,
    setCancelAction,
    actionBusy,
    reviewBookingId,
    setReviewBookingId,
    updateBooking,
    cancelBooking,
    submitReview,
  };
}
