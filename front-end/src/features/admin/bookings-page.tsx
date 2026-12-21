"use client";

import { formatBookingTime } from "@/shared/lib/booking-time";
import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { Account, Booking, apiRequest } from "@/lib/api";
import { SiteHeader } from "@/shared/components/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog } from "@/shared/ui/dialog";
import { AdminSearch, matchesAdminSearch } from "./admin-search";

type ReviewContext = { pendingBooking: Booking; previousOpenBooking: Booking | null };

const PAGE_SIZE = 20;
const statuses = ["REQUESTED", "PENDING_ADMIN_REVIEW", "ACCEPTED", "REJECTED", "COMPLETED", "CANCELLED"] as const;

export function AdminBookingsPage() {
  const router = useRouter();
  const [items, setItems] = useState<Booking[]>([]);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reviewingId, setReviewingId] = useState<string | null>(null);
  const [reviewContext, setReviewContext] = useState<ReviewContext | null>(null);
  const [reviewContextLoading, setReviewContextLoading] = useState(false);
  const [confirmReject, setConfirmReject] = useState(false);

  const loadBookings = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const account = await apiRequest<Account>("me");
      if (account.role !== "ADMIN") {
        router.replace("/login?next=/admin/bookings");
        return;
      }
      const query = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE + 1) });
      if (status) query.set("status", status);
      setItems(await apiRequest<Booking[]>(`admin/bookings?${query}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được danh sách lịch hẹn.");
    } finally {
      setLoading(false);
    }
  }, [page, router, status]);

  async function decideReview(bookingId: string, decision: "APPROVE" | "REJECT"): Promise<boolean> {
    setReviewingId(bookingId);
    setError("");
    try {
      await apiRequest(`admin/bookings/${bookingId}/review`, {
        method: "PATCH",
        body: JSON.stringify({ decision }),
      });
      await loadBookings();
      return true;
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không thể xử lý yêu cầu duyệt.");
      return false;
    } finally {
      setReviewingId(null);
    }
  }

  async function openReviewContext(bookingId: string) {
    setReviewContextLoading(true);
    setError("");
    try {
      setReviewContext(await apiRequest<ReviewContext>(`admin/bookings/${bookingId}/review-context`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Không tải được ngữ cảnh duyệt booking.");
    } finally {
      setReviewContextLoading(false);
    }
  }

  useEffect(() => { void Promise.resolve().then(loadBookings); }, [loadBookings]);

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

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section id="content-start" tabIndex={-1} className="mx-auto max-w-[1600px] scroll-mt-28 px-4 py-8 sm:px-6 sm:py-10">
        <p className="text-sm font-bold text-brand-600">Quản trị</p>
        <h1 className="mt-2 text-3xl font-bold text-text">Tra cứu lịch hẹn</h1>
        <div className="mt-5 flex flex-wrap items-center gap-3">
          <label htmlFor="booking-status-filter" className="text-sm font-semibold text-text">Trạng thái</label>
          <select id="booking-status-filter" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }} className="min-h-11 rounded-md border border-border bg-surface px-3 text-sm">
            <option value="">Tất cả</option>
            {statuses.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </div>
        <div className="mt-4">
          <AdminSearch id="admin-booking-search" label="Tìm lịch hẹn trong trang này" value={search} onChange={setSearch} />
        </div>
        {error && <p role="alert" className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger">{error}</p>}
        <div className="mt-5 overflow-x-auto rounded-lg border border-border bg-surface">
          {loading ? <p role="status" className="p-6 text-sm text-muted">Đang tải lịch hẹn…</p> : filteredBookings.length ? (
              <table className="w-full min-w-[900px] border-collapse text-left text-sm">
              <thead className="bg-bg text-xs uppercase tracking-wide text-muted"><tr><th className="p-4">Mã</th><th className="p-4">Khách hàng</th><th className="p-4">Nhà cung cấp</th><th className="p-4">Gói / danh mục</th><th className="p-4">Thời gian</th><th className="p-4">Địa chỉ</th><th className="p-4">Trạng thái</th><th className="p-4">Thao tác</th></tr></thead>
              <tbody>{filteredBookings.map((booking) => (
                <tr key={booking.id} className="border-t border-border transition-colors hover:bg-bg/70">
                  <td className="p-4 font-mono text-xs">{booking.id.slice(0, 8)}</td>
                  <td className="p-4">{booking.customerName}</td>
                  <td className="p-4">{booking.providerName}</td>
                  <td className="p-4">{booking.packageName ?? booking.categoryName}</td>
                  <td className="p-4">{formatBookingTime(booking.scheduledAt)}</td>
                  <td className="max-w-56 truncate p-4" title={booking.address}>{booking.address}</td>
                  <td className="p-4"><span className="rounded-full border border-border px-3 py-1 text-xs font-semibold">{booking.status === "PENDING_ADMIN_REVIEW" ? "Chờ Admin duyệt" : booking.status}</span></td>
                  <td className="p-4">{booking.status === "PENDING_ADMIN_REVIEW" && <button type="button" disabled={reviewContextLoading || reviewingId === booking.id} onClick={() => void openReviewContext(booking.id)} className="min-h-10 rounded-md border border-brand-600 px-3 text-xs font-semibold text-brand-700 disabled:opacity-50">{reviewContextLoading ? "Đang tải…" : "Xem xét"}</button>}</td>
                </tr>
              ))}</tbody>
            </table>
          ) : <p className="p-6 text-sm text-muted">{pageItems.length ? "Không tìm thấy lịch hẹn phù hợp trên trang này." : "Không có lịch hẹn ở trang này."}</p>}
        </div>
        <nav aria-label="Phân trang lịch hẹn" className="mt-5 flex items-center justify-center gap-4">
          <button type="button" disabled={page === 0 || loading} onClick={() => setPage((value) => value - 1)} className="min-h-11 rounded-md border border-border px-4 disabled:opacity-50">Trước</button>
          <span className="text-sm text-muted">Trang {page + 1}</span>
          <button type="button" disabled={items.length <= PAGE_SIZE || loading} onClick={() => setPage((value) => value + 1)} className="min-h-11 rounded-md border border-border px-4 disabled:opacity-50">Sau</button>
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
            <p className="mt-2">{reviewContext?.pendingBooking.customerName} · {reviewContext?.pendingBooking.packageName ?? reviewContext?.pendingBooking.categoryName}</p>
            <p className="mt-1 text-muted">{reviewContext?.pendingBooking.description}</p>
            <p className="mt-1 text-muted">{reviewContext?.pendingBooking.address} · {reviewContext?.pendingBooking.scheduledAt && formatBookingTime(reviewContext.pendingBooking.scheduledAt)}</p>
          </section>
          <section className="rounded-md border border-border p-4">
            <h3 className="font-bold">Booking đang mở trước đó</h3>
            {reviewContext?.previousOpenBooking ? <>
              <p className="mt-2">{reviewContext.previousOpenBooking.packageName ?? reviewContext.previousOpenBooking.categoryName} · {reviewContext.previousOpenBooking.status}</p>
              <p className="mt-1 text-muted">{reviewContext.previousOpenBooking.description}</p>
              <p className="mt-1 text-muted">{reviewContext.previousOpenBooking.scheduledAt && formatBookingTime(reviewContext.previousOpenBooking.scheduledAt)}</p>
            </> : <p className="mt-2 text-muted">Không còn booking mở trước đó để đối chiếu.</p>}
          </section>
          <p className="text-xs text-muted">Hệ thống hiện chưa có hồ sơ khiếu nại riêng; ngữ cảnh trên chỉ gồm thông tin hai booking.</p>
          <div className="flex justify-end gap-3">
            <button type="button" onClick={() => setConfirmReject(true)} className="min-h-11 rounded-md border border-danger bg-danger px-4 font-semibold text-white hover:border-danger-700 hover:bg-danger-700">Từ chối</button>
            <button type="button" disabled={reviewingId === reviewContext?.pendingBooking.id} onClick={() => reviewContext && void decideReview(reviewContext.pendingBooking.id, "APPROVE").then((succeeded) => { if (succeeded) setReviewContext(null); })} className="min-h-11 rounded-md bg-brand-600 px-4 font-semibold text-white disabled:opacity-50">Duyệt</button>
          </div>
        </div>
      </Dialog>
      <ConfirmDialog
        open={confirmReject}
        title="Từ chối yêu cầu đặt lịch?"
        description="Yêu cầu sẽ bị từ chối và không chuyển tới nhà cung cấp."
        confirmLabel="Từ chối yêu cầu"
        onCancel={() => setConfirmReject(false)}
        onConfirm={async () => {
          if (!reviewContext) return;
          if (await decideReview(reviewContext.pendingBooking.id, "REJECT")) {
            setConfirmReject(false);
            setReviewContext(null);
          }
        }}
      />
    </main>
  );
}
