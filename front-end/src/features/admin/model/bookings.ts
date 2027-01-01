import type { Booking } from "@/shared/model/booking-types";
import { apiRequest } from "@/lib/client/api";

export type ReviewContext = {
  pendingBooking: Booking;
  previousOpenBooking: Booking | null;
};

export function listBookings(page: number, status: string, pageSize: number) {
  const query = new URLSearchParams({
    page: String(page),
    size: String(pageSize + 1),
  });
  if (status) query.set("status", status);
  return apiRequest<Booking[]>(`admin/bookings?${query}`);
}

export function reviewBooking(
  bookingId: string,
  decision: "APPROVE" | "REJECT",
) {
  return apiRequest(`admin/bookings/${bookingId}/review`, {
    method: "PATCH",
    body: JSON.stringify({ decision }),
  });
}

export function getReviewContext(bookingId: string) {
  return apiRequest<ReviewContext>(
    `admin/bookings/${bookingId}/review-context`,
  );
}
