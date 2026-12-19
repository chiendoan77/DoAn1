"use client";


import styles from "./history-page.module.css";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, Booking, Review, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useToast } from "@/shared/ui/toast";

const statusLabels: Record<Booking["status"], string> = {
  REQUESTED: "Chờ nhà cung cấp xác nhận",
  PENDING_ADMIN_REVIEW: "Chờ quản trị viên duyệt",
  ACCEPTED: "Đã xác nhận",
  REJECTED: "Không thể nhận lịch",
  COMPLETED: "Đã hoàn thành",
  CANCELLED: "Đã hủy",
};
function formatDate(value: string) {
  return new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

export function HistoryPage() {
  const router = useRouter();
  const toast = useToast();
  const [account, setAccount] = useState<Account | null>(null);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [reviewingBookingId, setReviewingBookingId] = useState<string | null>(null);
  const [reviewRating, setReviewRating] = useState("5");
  const [reviewComment, setReviewComment] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [bookingAction, setBookingAction] = useState<{ bookingId: string; status: "ACCEPTED" | "REJECTED" | "COMPLETED"; title: string; description: string } | null>(null);
  const [cancelAction, setCancelAction] = useState<{ bookingId: string; title: string; description: string } | null>(null);
  const [actionBusy, setActionBusy] = useState(false);
  const [reviewBookingId, setReviewBookingId] = useState<string | null>(null);

  const loadHistory = useCallback(async () => {
    setError("");
    try {
      const current = await apiRequest<Account>("me");
      setAccount(current);
      if (current.role === "ADMIN") {
        router.replace("/admin/providers");
        return;
      }
      const results = await apiRequest<Booking[]>("bookings/mine");
      setBookings(results);
      setReviews(await apiRequest<Review[]>("reviews/mine"));
    } catch (cause) {
      if (cause instanceof Error && cause.message.includes("đăng nhập")) {
        router.replace("/login?next=/history");
        return;
      }
      setError(cause instanceof Error ? cause.message : "Không tải được lịch sử.");
    } finally {
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    void Promise.resolve().then(loadHistory);
  }, [loadHistory]);

  async function updateBooking(bookingId: string, status: "ACCEPTED" | "REJECTED" | "COMPLETED") {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<Booking>(`provider/bookings/${bookingId}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status }),
      });
      toast.success(status === "COMPLETED" ? "Đã đánh dấu lịch hẹn hoàn thành." : status === "ACCEPTED" ? "Đã nhận lịch hẹn." : "Đã từ chối lịch hẹn.");
      setBookingAction(null);
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không cập nhật được lịch hẹn.");
    } finally {
      setActionBusy(false);
    }
  }

  async function cancelBooking(bookingId: string, reason?: string) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<Booking>(`bookings/${bookingId}/cancel`, {
        method: "PATCH",
        body: JSON.stringify({ reason: reason?.trim() || undefined }),
      });
      toast.success("Đã hủy lịch hẹn thành công.");
      setCancelAction(null);
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không hủy được lịch hẹn.");
    } finally {
      setActionBusy(false);
    }
  }

  async function submitReview(bookingId: string) {
    setActionBusy(true);
    setError("");
    try {
      await apiRequest<Review>("reviews", {
        method: "POST",
        body: JSON.stringify({ bookingId, rating: Number(reviewRating), comment: reviewComment }),
      });
      setReviewingBookingId(null);
      setReviewBookingId(null);
      setReviewComment("");
      toast.success("Đã gửi đánh giá.");
      await loadHistory();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không gửi được đánh giá.");
    } finally {
      setActionBusy(false);
    }
  }

  return (
    <main id="main-content" className={styles.pageRoot}>
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className={styles.sectionBlock}>
        <p className={styles.supportingText}>Tài khoản</p>
        <h1 className={styles.pageTitle}>Lịch sử hoạt động</h1>
        {account && <p className={styles.supportingTextPrimary}>Xin chào {account.fullName} · {account.role === "CUSTOMER" ? "Khách hàng" : "Nhà cung cấp"}</p>}

        {error && <p role="alert" className={styles.supportingTextSecondary}>{error}</p>}
        {loading ? (
          <p className={styles.supportingTextTertiary}>Đang tải lịch sử…</p>
        ) : bookings.length === 0 ? (
          <div className={styles.containerBalanced}>
            <p className={styles.supportingTextCompact}>Chưa có lịch sử đặt dịch vụ</p>
            <p className={styles.supportingTextPrimary}>{account?.role === "PROVIDER" ? "Yêu cầu của khách hàng sẽ xuất hiện tại đây." : "Chọn một dịch vụ để gửi yêu cầu đầu tiên."}</p>
            {account?.role === "CUSTOMER" && <Link className={styles.actionLink} href="/#services">Khám phá dịch vụ</Link>}
          </div>
        ) : (
          <div className={styles.containerQuiet}>
            {bookings.map((booking) => (
              <article key={booking.id} className={styles.card}>
                <div className={styles.containerDense}>
                  <div>
                    <p className={styles.supportingTextMuted}>{booking.categoryName}</p>
                    <h2 className={styles.sectionTitle}>
                      {account?.role === "CUSTOMER" ? booking.providerName : `Khách hàng: ${booking.customerName}`}
                    </h2>
                    <p className={styles.supportingTextPrimary}>{formatDate(booking.scheduledAt)} · {booking.address}</p>
                    <p className={styles.supportingTextWide}>{booking.description}</p>
                    {booking.status === "CANCELLED" && booking.cancelReason && (
                      <p className="mt-2 text-xs font-medium text-red-600">Lý do hủy: {booking.cancelReason}</p>
                    )}
                  </div>
                  <span className={styles.inlineLabel}>{statusLabels[booking.status]}</span>
                </div>
                {account?.role === "PROVIDER" && (
                  <div className={styles.containerSoft}>
                    {booking.status === "REQUESTED" && (
                      <>
                        <button className={styles.actionButton} onClick={() => setBookingAction({ bookingId: booking.id, status: "ACCEPTED", title: "Xác nhận nhận lịch?", description: `Lịch hẹn của khách ${booking.customerName} sẽ chuyển sang trạng thái đã xác nhận.` })}>Nhận lịch</button>
                        <button className={styles.actionButtonPrimary} onClick={() => setBookingAction({ bookingId: booking.id, status: "REJECTED", title: "Từ chối lịch hẹn?", description: `Lịch hẹn của khách ${booking.customerName} sẽ kết thúc với trạng thái đã từ chối.` })}>Từ chối</button>
                      </>
                    )}
                    {booking.status === "ACCEPTED" && (
                      <>
                        <button className={styles.actionButton} onClick={() => setBookingAction({ bookingId: booking.id, status: "COMPLETED", title: "Xác nhận đã hoàn thành?", description: "Thao tác này không hoàn tác được; hai bên có thể gửi đánh giá sau khi hoàn thành." })}>Đánh dấu hoàn thành</button>
                        <button className={styles.actionButtonPrimary} onClick={() => setCancelAction({ bookingId: booking.id, title: "Hủy lịch hẹn đã nhận?", description: `Lịch hẹn với khách ${booking.customerName} sẽ bị hủy. Thông báo hủy kèm lý do sẽ được gửi cho khách hàng.` })}>Hủy lịch</button>
                      </>
                    )}
                  </div>
                )}
                {account?.role === "CUSTOMER" && (booking.status === "REQUESTED" || booking.status === "PENDING_ADMIN_REVIEW" || booking.status === "ACCEPTED") && (
                  <div className={styles.containerSoft}>
                    <button
                      className={styles.actionButtonPrimary}
                      onClick={() => setCancelAction({
                        bookingId: booking.id,
                        title: "Hủy yêu cầu đặt lịch?",
                        description: `Bạn có chắc muốn hủy lịch hẹn với ${booking.providerName}? Thông báo hủy kèm lý do sẽ được gửi cho nhà cung cấp.`
                      })}
                    >
                      Hủy lịch hẹn
                    </button>
                  </div>
                )}
                {booking.status === "COMPLETED" && !reviews.some((review) => review.bookingId === booking.id) && (
                  <div className={styles.containerStrong}>
                    {reviewingBookingId === booking.id ? (
                      <div className={styles.containerBalanced}>
                        <label className={styles.fieldLabel}>
                          Số sao
                          <select value={reviewRating} onChange={(event) => setReviewRating(event.target.value)} className={styles.selectInput}>
                            {[5, 4, 3, 2, 1].map((rating) => <option key={rating} value={rating}>{rating} sao</option>)}
                          </select>
                        </label>
                        <label className={styles.fieldLabel}>
                          Nhận xét
                          <input maxLength={1000} value={reviewComment} onChange={(event) => setReviewComment(event.target.value)} className={styles.textInput} placeholder="Chia sẻ trải nghiệm (không bắt buộc)" />
                        </label>
                        <button type="button" className={styles.actionButtonSecondary} onClick={() => setReviewBookingId(booking.id)}>Xem lại đánh giá</button>
                      </div>
                    ) : (
                      <button className={styles.actionButtonTertiary} onClick={() => setReviewingBookingId(booking.id)}>
                        Đánh giá {account?.role === "CUSTOMER" ? "nhà cung cấp" : "khách hàng"}
                      </button>
                    )}
                  </div>
                )}
                {booking.status === "COMPLETED" && reviews.some((review) => review.bookingId === booking.id) && (
                  <p className={styles.supportingTextNarrow}>Bạn đã gửi đánh giá cho lịch hẹn này.</p>
                )}
              </article>
            ))}
          </div>
        )}
      </section>
      <ConfirmDialog
        open={bookingAction !== null}
        title={bookingAction?.title ?? "Cập nhật lịch hẹn?"}
        description={bookingAction?.description ?? ""}
        confirmLabel={bookingAction?.status === "ACCEPTED" ? "Nhận lịch" : bookingAction?.status === "REJECTED" ? "Từ chối" : "Xác nhận hoàn thành"}
        loading={actionBusy}
        onCancel={() => setBookingAction(null)}
        onConfirm={() => bookingAction ? void updateBooking(bookingAction.bookingId, bookingAction.status) : undefined}
      />
      <ConfirmDialog
        open={reviewBookingId !== null}
        title="Gửi đánh giá?"
        description="Đánh giá không thể sửa hoặc xóa sau khi gửi."
        confirmLabel="Gửi đánh giá"
        loading={actionBusy}
        onCancel={() => setReviewBookingId(null)}
        onConfirm={() => reviewBookingId ? void submitReview(reviewBookingId) : undefined}
      >
        <div className="rounded-md border border-border bg-bg p-4 text-sm">
          <p className="font-bold">{reviewRating} sao</p>
          <p className="mt-2 text-muted">{reviewComment.trim() || "Không có nhận xét."}</p>
        </div>
      </ConfirmDialog>
      <ConfirmDialog
        open={cancelAction !== null}
        title={cancelAction?.title ?? "Hủy lịch hẹn?"}
        description={cancelAction?.description ?? ""}
        confirmLabel="Xác nhận hủy"
        cancelLabel="Quay lại"
        requireReason={true}
        loading={actionBusy}
        onCancel={() => setCancelAction(null)}
        onConfirm={(reason) => cancelAction ? void cancelBooking(cancelAction.bookingId, reason) : undefined}
      />
    </main>
  );
}
