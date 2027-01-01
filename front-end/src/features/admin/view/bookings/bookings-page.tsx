"use client";

import { Badge } from "@/shared/ui/badge";
import { Button } from "@/shared/ui/button";
import { Select } from "@/shared/ui/select";
import { formatBookingTime } from "@/shared/utils/booking-time";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog } from "@/shared/ui/dialog";
import { AdminSearch } from "@/shared/components/admin-search";
import { useAdminBookingsViewModel } from "@/features/admin/view-model/use-bookings";

const statuses = [
  "REQUESTED",
  "PENDING_ADMIN_REVIEW",
  "ACCEPTED",
  "REJECTED",
  "COMPLETED",
  "CANCELLED",
] as const;

export function AdminBookingsPage() {
  const {
    page,
    setPage,
    status,
    changeStatus,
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
  } = useAdminBookingsViewModel();

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section
        id="content-start"
        tabIndex={-1}
        className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10"
      >
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Tra cứu lịch hẹn</h1>
        <div className="mt-6 form-field w-fit">
          <label htmlFor="booking-status-filter" className="font-semibold">
            Trạng thái
          </label>
          <Select
            id="booking-status-filter"
            value={status}
            onChange={(event) => changeStatus(event.target.value)}
            className="min-h-11 rounded-md border border-border bg-surface px-3 text-sm"
          >
            <option value="">Tất cả</option>
            {statuses.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </Select>
        </div>
        <div className="mt-4">
          <AdminSearch
            id="admin-booking-search"
            label="Tìm lịch hẹn trong trang này"
            value={search}
            onChange={setSearch}
          />
        </div>
        {error && (
          <p
            role="alert"
            className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger"
          >
            {error}
          </p>
        )}
        <div className="mt-5 overflow-x-auto rounded-lg border border-border bg-surface">
          {loading ? (
            <p role="status" className="shimmer p-6 text-sm text-muted">
              Đang tải lịch hẹn…
            </p>
          ) : filteredBookings.length ? (
            <table className="w-full min-w-[900px] border-collapse text-left text-sm">
              <thead className="bg-bg text-xs uppercase tracking-wide text-muted">
                <tr>
                  <th className="p-4">Mã</th>
                  <th className="p-4">Khách hàng</th>
                  <th className="p-4">Nhà cung cấp</th>
                  <th className="p-4">Gói / danh mục</th>
                  <th className="p-4">Thời gian</th>
                  <th className="p-4">Địa chỉ</th>
                  <th className="p-4">Trạng thái</th>
                  <th className="p-4">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {filteredBookings.map((booking) => (
                  <tr
                    key={booking.id}
                    className="border-t border-border transition-colors hover:bg-bg/70"
                  >
                    <td className="p-4 font-mono text-xs">
                      {booking.id.slice(0, 8)}
                    </td>
                    <td className="p-4">{booking.customerName}</td>
                    <td className="p-4">{booking.providerName}</td>
                    <td className="p-4">
                      {booking.packageName ?? booking.categoryName}
                    </td>
                    <td className="p-4">
                      {formatBookingTime(booking.scheduledAt)}
                    </td>
                    <td
                      className="max-w-56 truncate p-4"
                      title={booking.address}
                    >
                      {booking.address}
                    </td>
                    <td className="p-4">
                      <Badge
                        tone={
                          ["COMPLETED", "ACCEPTED"].includes(booking.status)
                            ? "success"
                            : ["REJECTED", "CANCELLED"].includes(booking.status)
                              ? "danger"
                              : "warning"
                        }
                      >
                        {booking.status === "PENDING_ADMIN_REVIEW"
                          ? "Chờ Admin duyệt"
                          : booking.status}
                      </Badge>
                    </td>
                    <td className="p-4">
                      {booking.status === "PENDING_ADMIN_REVIEW" && (
                        <Button
                          variant="secondary"
                          type="button"
                          disabled={
                            reviewContextLoading || reviewingId === booking.id
                          }
                          onClick={() => void openReviewContext(booking.id)}
                        >
                          {reviewContextLoading ? "Đang tải…" : "Xem xét"}
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <p className="empty-art p-6 text-center text-sm text-muted">
              {pageItems.length
                ? "Không tìm thấy lịch hẹn phù hợp trên trang này."
                : "Không có lịch hẹn ở trang này."}
            </p>
          )}
        </div>
        <nav
          aria-label="Phân trang lịch hẹn"
          className="mt-5 flex items-center justify-center gap-4"
        >
          <Button
            variant="secondary"
            type="button"
            disabled={page === 0 || loading}
            onClick={() => setPage((value) => value - 1)}
          >
            Trước
          </Button>
          <span className="text-sm text-muted">Trang {page + 1}</span>
          <Button
            variant="secondary"
            type="button"
            disabled={!hasNextPage || loading}
            onClick={() => setPage((value) => value + 1)}
          >
            Sau
          </Button>
        </nav>
      </section>
      <Dialog
        open={reviewContext !== null}
        title="Xem xét booking lặp"
        description="Booking thứ hai đang giữ slot và quota đến khi Admin ra quyết định."
        onClose={() => setReviewContext(null)}
      >
        <div className="grid gap-4 text-sm">
          <section className="rounded-md border border-border p-4">
            <h3 className="font-bold">Yêu cầu đang chờ duyệt</h3>
            <p className="mt-2">
              {reviewContext?.pendingBooking.customerName} ·{" "}
              {reviewContext?.pendingBooking.packageName ??
                reviewContext?.pendingBooking.categoryName}
            </p>
            <p className="mt-1 text-muted">
              {reviewContext?.pendingBooking.description}
            </p>
            <p className="mt-1 text-muted">
              {reviewContext?.pendingBooking.address} ·{" "}
              {reviewContext?.pendingBooking.scheduledAt &&
                formatBookingTime(reviewContext.pendingBooking.scheduledAt)}
            </p>
          </section>
          <section className="rounded-md border border-border p-4">
            <h3 className="font-bold">Booking đang mở trước đó</h3>
            {reviewContext?.previousOpenBooking ? (
              <>
                <p className="mt-2">
                  {reviewContext.previousOpenBooking.packageName ??
                    reviewContext.previousOpenBooking.categoryName}{" "}
                  · {reviewContext.previousOpenBooking.status}
                </p>
                <p className="mt-1 text-muted">
                  {reviewContext.previousOpenBooking.description}
                </p>
                <p className="mt-1 text-muted">
                  {reviewContext.previousOpenBooking.scheduledAt &&
                    formatBookingTime(
                      reviewContext.previousOpenBooking.scheduledAt,
                    )}
                </p>
              </>
            ) : (
              <p className="mt-2 text-muted">
                Không còn booking mở trước đó để đối chiếu.
              </p>
            )}
          </section>
          <p className="text-xs text-muted">
            Hệ thống hiện chưa có hồ sơ khiếu nại riêng; ngữ cảnh trên chỉ gồm
            thông tin hai booking.
          </p>
          <div className="flex justify-end gap-3">
            <Button
              variant="destructive"
              type="button"
              onClick={() => setConfirmReject(true)}
            >
              Từ chối
            </Button>
            <Button
              type="button"
              disabled={reviewingId === reviewContext?.pendingBooking.id}
              onClick={() => void decideReview("APPROVE")}
            >
              Duyệt
            </Button>
          </div>
        </div>
      </Dialog>
      <ConfirmDialog
        open={confirmReject}
        title="Từ chối yêu cầu đặt lịch?"
        description="Yêu cầu sẽ bị từ chối và không chuyển tới nhà cung cấp."
        confirmLabel="Từ chối yêu cầu"
        onCancel={() => setConfirmReject(false)}
        onConfirm={() => decideReview("REJECT")}
      />
    </main>
  );
}
