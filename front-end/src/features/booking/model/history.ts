import type { Booking, Review } from "@/shared/model/booking-types";
import { apiRequest } from "@/lib/api";

export function listBookings() {
  return apiRequest<Booking[]>("bookings/mine");
}

export function listReviews() {
  return apiRequest<Review[]>("reviews/mine");
}

export function changeBookingStatus(
  bookingId: string,
  status: "ACCEPTED" | "REJECTED" | "COMPLETED",
) {
  return apiRequest<Booking>(`provider/bookings/${bookingId}/status`, {
    method: "PATCH",
    body: JSON.stringify({ status }),
  });
}

export function cancelAppointment(bookingId: string, reason?: string) {
  return apiRequest<Booking>(`bookings/${bookingId}/cancel`, {
    method: "PATCH",
    body: JSON.stringify({ reason: reason?.trim() || undefined }),
  });
}

export function createReview(
  bookingId: string,
  reviewRating: string,
  reviewComment: string,
) {
  return apiRequest<Review>("reviews", {
    method: "POST",
    body: JSON.stringify({
      bookingId,
      rating: Number(reviewRating),
      comment: reviewComment,
    }),
  });
}
