"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, Review, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { Button } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { EmptyState } from "@/shared/ui/skeleton";
import { useToast } from "@/shared/ui/toast";
import { errorMessage, requestStatus } from "./admin-request";
import { AdminSearch, matchesAdminSearch } from "./admin-search";

const PAGE_SIZE = 20;

export function AdminReviewsPage() {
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
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/");
        return;
      }
      setReviews(await apiRequest<Review[]>(`admin/reviews?page=${page}&size=${PAGE_SIZE}`));
    } catch (cause) {
      if (requestStatus(cause) === 401) {
        router.replace("/login?next=/admin/reviews");
      } else {
        setError(requestStatus(cause) === 403
          ? "Bạn không có quyền xem danh sách đánh giá quản trị."
          : errorMessage(cause, "Không tải được danh sách đánh giá."));
      }
    } finally {
      setLoading(false);
    }
  }, [page, router]);

  useEffect(() => { void Promise.resolve().then(loadReviews); }, [loadReviews]);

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
      const updated = await apiRequest<Review>(`admin/reviews/${selected.id}/moderation`, {
        method: "PATCH",
        body: JSON.stringify({ hidden, reason }),
      });
      setReviews((current) => current.map((review) => review.id === selected.id ? updated : review));
      setSelected(null);
      toast.success(hidden ? "Đã ẩn đánh giá." : "Đã hiện lại đánh giá.");
    } catch (cause) {
      if (requestStatus(cause) === 401) {
        router.replace("/login?next=/admin/reviews");
      } else {
        const message = requestStatus(cause) === 403
          ? "Bạn không có quyền kiểm duyệt đánh giá."
          : errorMessage(cause, "Không cập nhật được đánh giá.");
        setError(message);
        toast.error(message);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10">
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Kiểm duyệt đánh giá</h1>
        <p className="mt-2 text-sm text-muted">Đánh giá đang ẩn vẫn xuất hiện tại đây để Admin có thể xem lại.</p>
        {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        <div className="mt-5">
          <AdminSearch id="admin-review-search" label="Tìm đánh giá trong trang này" value={search} onChange={setSearch} />
        </div>

        <div className="mt-5 space-y-3">
          {loading ? (
            Array.from({ length: 3 }, (_, index) => <div key={index} role="status" aria-label="Đang tải đánh giá" className="min-h-[132px] space-y-2 rounded-lg border border-border bg-surface p-4"><div className="h-4 w-40 animate-pulse rounded bg-brand-100" /><div className="h-4 w-full animate-pulse rounded bg-brand-100" /><div className="h-8 w-28 animate-pulse rounded bg-brand-100" /></div>)
          ) : filteredReviews.length ? filteredReviews.map((review) => (
            <article key={review.id} className="grid min-h-[132px] grid-cols-1 items-center gap-3 rounded-lg border border-border bg-surface px-4 py-3 shadow-sm transition-shadow hover:shadow-md sm:grid-cols-[minmax(0,1fr)_auto] sm:gap-5">
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
                  <p className="font-semibold text-text">{review.reviewerRole} · {review.reviewerAccountId?.slice(0, 8) ?? review.id.slice(0, 8)}</p>
                  <p className="text-xs text-muted">Đối tượng: {review.targetRole} · {review.targetId?.slice(0, 8) ?? "—"}</p>
                  <span className="rounded-full bg-brand-50 px-3 py-1 text-sm font-bold text-brand-700" aria-label={`${review.rating} trên 5 sao`}>★ {review.rating}/5</span>
                </div>
                <p className="mt-2 line-clamp-2 whitespace-pre-wrap text-sm leading-5 text-text">{review.comment || "Không có nhận xét."}</p>
                {review.comment.length > 180 && (
                  <details className="mt-1">
                    <summary className="w-fit cursor-pointer text-xs font-semibold text-brand-700">Xem toàn bộ nhận xét</summary>
                    <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-text">{review.comment}</p>
                  </details>
                )}
                <p className="mt-2 text-xs text-muted">Booking {review.bookingId.slice(0, 8)} · {new Date(review.createdAt).toLocaleDateString("vi-VN")}</p>
                {review.hidden && review.hiddenReason && (
                  <details className="mt-1">
                    <summary className="w-fit cursor-pointer text-xs font-semibold text-muted">Xem lý do ẩn</summary>
                    <p className="mt-1 text-sm text-muted">{review.hiddenReason}</p>
                  </details>
                )}
              </div>
              <div className="flex items-center justify-between gap-3 border-t border-border pt-3 sm:flex-col sm:items-end sm:border-t-0 sm:pt-0">
                <span className={`rounded-full px-3 py-1 text-xs font-semibold ${review.hidden ? "bg-danger-bg text-danger" : "bg-success-bg text-success"}`}>
                  {review.hidden ? "Đang ẩn" : "Đang hiển thị"}
                </span>
                <Button type="button" variant={review.hidden ? "secondary" : "destructive"} onClick={() => setSelected(review)}>
                  {review.hidden ? "Hiện lại" : "Ẩn đánh giá"}
                </Button>
              </div>
            </article>
          )) : (
            <EmptyState
              title={reviews.length ? "Không tìm thấy đánh giá phù hợp" : "Chưa có đánh giá"}
              description={reviews.length ? "Thử từ khóa khác để tìm trong trang này." : "Các đánh giá sẽ xuất hiện ở đây để Admin kiểm duyệt."}
            />
          )}
        </div>

        {!loading && (page > 0 || reviews.length === PAGE_SIZE) && (
          <nav aria-label="Phân trang đánh giá" className="mt-6 flex items-center justify-center gap-4">
            <Button type="button" variant="secondary" disabled={page === 0 || loading} onClick={() => setPage((current) => current - 1)}>Trước</Button>
            <span className="text-sm text-muted">Trang {page + 1}</span>
            <Button type="button" variant="secondary" disabled={reviews.length < PAGE_SIZE || loading} onClick={() => setPage((current) => current + 1)}>Sau</Button>
          </nav>
        )}
      </section>

      <ConfirmDialog
        open={selected !== null}
        title={selected?.hidden ? "Hiện lại đánh giá?" : "Ẩn đánh giá?"}
        description="Nhập lý do để lưu lại quyết định kiểm duyệt."
        confirmLabel={selected?.hidden ? "Hiện đánh giá" : "Ẩn đánh giá"}
        requireReason
        loading={busy}
        onCancel={() => setSelected(null)}
        onConfirm={(reason) => void moderate(reason)}
      />
    </main>
  );
}
