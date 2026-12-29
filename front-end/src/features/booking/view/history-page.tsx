"use client";

import { Button } from "@/shared/ui/button";
import { Badge } from "@/shared/ui/badge";
import { Skeleton } from "@/shared/ui/skeleton";
import { Select } from "@/shared/ui/select";
import { formatBookingTime } from "@/shared/lib/booking-time";
import styles from "./history-page.module.css";
import Link from "next/link";
import type { Booking } from "@/shared/model/booking-types";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { useHistoryViewModel } from "../view-model/use-history";

const statusLabels: Record<Booking["status"], string> = {
  REQUESTED: "Chờ nhà cung cấp xác nhận",
  PENDING_ADMIN_REVIEW: "Chờ quản trị viên duyệt",
  ACCEPTED: "Đã xác nhận",
  REJECTED: "Không thể nhận lịch",
  COMPLETED: "Đã hoàn thành",
  CANCELLED: "Đã hủy",
};

function formatDate(value: string) {
  return formatBookingTime(value);
}

export function HistoryPage() {
  const {
    account,
    bookings,
    reviewingBookingId,
    beginReview,
    cancelReview,
    editingReview,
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
  } = useHistoryViewModel();

  return (
    <main id="main-content" className={styles.pageRoot}>
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className={styles.sectionBlock}>
        <p className={styles.supportingText}>Tài khoản</p>
        <h1 className={styles.pageTitle}>Lịch sử hoạt động</h1>
        {account && (
          <p className={styles.supportingTextPrimary}>
            Xin chào {account.fullName} ·{" "}
            {account.role === "CUSTOMER" ? "Khách hàng" : "Nhà cung cấp"}
          </p>
        )}

        {error && (
          <p role="alert" className={styles.supportingTextSecondary}>
            {error}
          </p>
        )}
        {loading ? (
          <div role="status" className="mt-6 grid gap-4">
            <span className="sr-only">Đang tải lịch sử…</span>
            <Skeleton className="h-36" />
            <Skeleton className="h-36" />
          </div>
        ) : bookings.length === 0 ? (
          <div className="empty-art mt-8 rounded-lg border border-border bg-surface p-8 text-center">
            <p className={styles.supportingTextCompact}>
              Chưa có lịch sử đặt dịch vụ
            </p>
            <p className={styles.supportingTextPrimary}>
              {account?.role === "PROVIDER"
                ? "Yêu cầu của khách hàng sẽ xuất hiện tại đây."
                : "Chọn một dịch vụ để gửi yêu cầu đầu tiên."}
            </p>
            {account?.role === "CUSTOMER" && (
              <Link className="action primary mt-5" href="/#services">
                Khám phá dịch vụ
              </Link>
            )}
          </div>
        ) : (
          <div className={styles.containerQuiet}>
            {bookings.map((booking) => (
              <article key={booking.id} className={styles.card}>
                <div className={styles.containerDense}>
                  <div>
                    <p className={styles.supportingTextMuted}>
                      {booking.categoryName}
                    </p>
                    <h2 className={styles.sectionTitle}>
                      {account?.role === "CUSTOMER"
                        ? booking.providerName
                        : `Khách hàng: ${booking.customerName}`}
                    </h2>
                    <p className={styles.supportingTextPrimary}>
                      {formatDate(booking.scheduledAt)} · {booking.address}
                    </p>
                    <p className={styles.supportingTextWide}>
                      {booking.description}
                    </p>
                    {booking.status === "CANCELLED" && booking.cancelReason && (
                      <p className="mt-2 text-xs font-medium text-danger">
                        Lý do hủy: {booking.cancelReason}
                      </p>
                    )}
                  </div>
                  <Badge
                    tone={
                      ["CANCELLED", "REJECTED"].includes(booking.status)
                        ? "danger"
                        : ["ACCEPTED", "COMPLETED"].includes(booking.status)
                          ? "success"
                          : "warning"
                    }
                  >
                    {statusLabels[booking.status]}
                  </Badge>
                </div>
                {account?.role === "PROVIDER" && (
                  <div className={styles.containerSoft}>
                    {booking.status === "REQUESTED" && (
                      <>
                        <Button
                          size="sm"
                          onClick={() =>
                            setBookingAction({
                              bookingId: booking.id,
                              status: "ACCEPTED",
                              title: "Xác nhận nhận lịch?",
                              description: `Lịch hẹn của khách ${booking.customerName} sẽ chuyển sang trạng thái đã xác nhận.`,
                            })
                          }
                        >
                          Nhận lịch
                        </Button>
                        <Button
                          variant="destructive"
                          size="sm"
                          onClick={() =>
                            setBookingAction({
                              bookingId: booking.id,
                              status: "REJECTED",
                              title: "Từ chối lịch hẹn?",
                              description: `Lịch hẹn của khách ${booking.customerName} sẽ kết thúc với trạng thái đã từ chối.`,
                            })
                          }
                        >
                          Từ chối
                        </Button>
                      </>
                    )}
                    {booking.status === "ACCEPTED" && (
                      <>
                        <Button
                          size="sm"
                          onClick={() =>
                            setBookingAction({
                              bookingId: booking.id,
                              status: "COMPLETED",
                              title: "Xác nhận đã hoàn thành?",
                              description:
                                "Thao tác này không hoàn tác được; hai bên có thể gửi đánh giá sau khi hoàn thành.",
                            })
                          }
                        >
                          Đánh dấu hoàn thành
                        </Button>
                        <Button
                          variant="destructive"
                          size="sm"
                          onClick={() =>
                            setCancelAction({
                              bookingId: booking.id,
                              title: "Hủy lịch hẹn đã nhận?",
                              description: `Lịch hẹn với khách ${booking.customerName} sẽ bị hủy. Thông báo hủy kèm lý do sẽ được gửi cho khách hàng.`,
                            })
                          }
                        >
                          Hủy lịch
                        </Button>
                      </>
                    )}
                  </div>
                )}
                {booking.canCustomerCancel && (
                  <div className={styles.containerSoft}>
                    <Button
                      variant="destructive"
                      size="sm"
                      onClick={() =>
                        setCancelAction({
                          bookingId: booking.id,
                          title: "Hủy yêu cầu đặt lịch?",
                          description: `Bạn có chắc muốn hủy lịch hẹn với ${booking.providerName}? Thông báo hủy kèm lý do sẽ được gửi cho nhà cung cấp.`,
                        })
                      }
                    >
                      Hủy lịch hẹn
                    </Button>
                  </div>
                )}
                {booking.status === "COMPLETED" && !booking.review?.hidden && (
                  <div className={styles.containerStrong}>
                    {reviewingBookingId === booking.id ? (
                      <div className={styles.containerBalanced}>
                        <label className={`floating ${styles.fieldLabel}`}>
                          <span>Số sao</span>
                          <Select
                            value={reviewRating}
                            onChange={(event) =>
                              setReviewRating(event.target.value)
                            }
                            className={styles.selectInput}
                          >
                            {[5, 4, 3, 2, 1].map((rating) => (
                              <option key={rating} value={rating}>
                                {rating} sao
                              </option>
                            ))}
                          </Select>
                        </label>
                        <label className={`floating ${styles.fieldLabel}`}>
                          <span>Nhận xét</span>
                          <input
                            maxLength={1000}
                            value={reviewComment}
                            onChange={(event) =>
                              setReviewComment(event.target.value)
                            }
                            className={styles.textInput}
                            placeholder="Chia sẻ trải nghiệm (không bắt buộc)"
                          />
                        </label>
                        <div className="flex flex-wrap items-center gap-2">
                          <Button size="sm" variant="cancel" onClick={cancelReview}>
                            Hủy
                          </Button>
                          <Button
                            size="sm"
                            onClick={() => setReviewBookingId(booking.id)}
                          >
                            Xem lại đánh giá
                          </Button>
                        </div>
                      </div>
                    ) : booking.review ? (
                      <div className="flex flex-wrap items-center justify-between gap-3">
                        <p className="min-w-0 break-words text-sm">
                          <strong>{booking.review.rating} sao</strong>
                          {booking.review.comment && ` · ${booking.review.comment}`}
                        </p>
                        <Button size="sm" onClick={() => beginReview(booking.id)}>
                          Sửa đánh giá
                        </Button>
                      </div>
                    ) : (
                      <Button size="sm" onClick={() => beginReview(booking.id)}>
                        Đánh giá{" "}
                        {account?.role === "CUSTOMER"
                          ? "nhà cung cấp"
                          : "khách hàng"}
                      </Button>
                    )}
                  </div>
                )}
                {booking.review?.hidden && (
                  <p className={styles.supportingTextNarrow}>
                    Đánh giá đang bị ẩn. Bạn có thể sửa khi đánh giá hiển thị lại.
                  </p>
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
        confirmLabel={
          bookingAction?.status === "ACCEPTED"
            ? "Nhận lịch"
            : bookingAction?.status === "REJECTED"
              ? "Từ chối"
              : "Xác nhận hoàn thành"
        }
        loading={actionBusy}
        onCancel={() => setBookingAction(null)}
        onConfirm={() =>
          bookingAction
            ? void updateBooking(bookingAction.bookingId, bookingAction.status)
            : undefined
        }
      />
      <ConfirmDialog
        open={reviewBookingId !== null}
        title={editingReview ? "Lưu thay đổi đánh giá?" : "Gửi đánh giá?"}
        description="Bạn có thể sửa đánh giá khi bài đang hiển thị. Hiện chưa hỗ trợ xóa đánh giá."
        confirmLabel={editingReview ? "Lưu thay đổi" : "Gửi đánh giá"}
        loading={actionBusy}
        onCancel={() => setReviewBookingId(null)}
        onConfirm={() =>
          reviewBookingId ? void submitReview(reviewBookingId) : undefined
        }
      >
        <div className="rounded-md border border-border bg-bg p-4 text-sm">
          <p className="font-bold">{reviewRating} sao</p>
          <p className="mt-2 text-muted">
            {reviewComment.trim() || "Không có nhận xét."}
          </p>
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
        onConfirm={(reason) =>
          cancelAction
            ? void cancelBooking(cancelAction.bookingId, reason)
            : undefined
        }
      />
    </main>
  );
}
