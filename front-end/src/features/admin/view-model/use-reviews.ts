import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { Review } from "@/shared/model/booking-types";
import { useToast } from "@/shared/ui/toast";
import { errorMessage, requestStatus } from "../model/admin-request";
import { matchesAdminSearch } from "@/shared/utils/admin-search";
import { getCurrentAccount } from "@/shared/model/session";
import { listReviews, moderateReview } from "../model/reviews";

const PAGE_SIZE = 20;

export function useAdminReviewsViewModel() {
  const router = useRouter();
  const toast = useToast();
  const [reviews, setReviews] = useState<Review[]>([]);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [selected, setSelected] = useState<Review | null>(null);
  const [search, setSearch] = useState("");

  const loadReviews = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await getCurrentAccount();
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      setReviews(await listReviews(page, PAGE_SIZE));
    } catch (cause) {
      if (requestStatus(cause) === 401) {
        router.replace("/login?next=/admin/reviews");
      } else {
        setError(
          requestStatus(cause) === 403
            ? "Bạn không có quyền xem danh sách đánh giá quản trị."
            : errorMessage(cause, "Không tải được danh sách đánh giá."),
        );
      }
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => {
    void Promise.resolve().then(loadReviews);
  }, [loadReviews]);

  const hasNextPage = reviews.length === PAGE_SIZE;
  const filteredReviews = reviews.filter((review) =>
    matchesAdminSearch(
      search,
      review.reviewerRole,
      review.reviewerAccountId,
      review.targetRole,
      review.targetId,
      review.rating,
      review.comment,
      review.bookingId,
      review.createdAt,
      review.hidden ? "đang ẩn" : "đang hiển thị",
      review.hiddenReason,
    ),
  );

  async function moderate(reason?: string) {
    if (!selected || !reason) return;
    const hidden = !selected.hidden;
    setBusy(true);
    setError("");
    try {
      const updated = await moderateReview(selected, hidden, reason);
      setReviews((current) =>
        current.map((review) => (review.id === selected.id ? updated : review)),
      );
      setSelected(null);
      toast.success(hidden ? "Đã ẩn đánh giá." : "Đã hiện lại đánh giá.");
    } catch (cause) {
      if (requestStatus(cause) === 401) {
        router.replace("/login?next=/admin/reviews");
      } else {
        const message =
          requestStatus(cause) === 403
            ? "Bạn không có quyền kiểm duyệt đánh giá."
            : errorMessage(cause, "Không cập nhật được đánh giá.");
        setError(message);
        toast.error(message);
      }
    } finally {
      setBusy(false);
    }
  }

  return {
    reviews,
    page,
    setPage,
    loading,
    busy,
    error,
    selected,
    setSelected,
    search,
    setSearch,
    hasNextPage,
    filteredReviews,
    moderate,
  };
}
