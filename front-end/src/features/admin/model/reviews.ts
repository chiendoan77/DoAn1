import type { Review } from "@/shared/model/booking-types";
import { apiRequest } from "@/lib/client/api";

export function listReviews(page: number, pageSize: number) {
  return apiRequest<Review[]>(`admin/reviews?page=${page}&size=${pageSize}`);
}

export function moderateReview(
  selected: Review,
  hidden: boolean,
  reason: string,
) {
  return apiRequest<Review>(`admin/reviews/${selected.id}/moderation`, {
    method: "PATCH",
    body: JSON.stringify({ hidden, reason }),
  });
}
