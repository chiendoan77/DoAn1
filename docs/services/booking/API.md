# Booking API

Public API đi qua Gateway. Mọi endpoint trừ internal review eligibility yêu cầu xác thực đúng role; provider chỉ có thể cập nhật booking được gán cho tài khoản đó.

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| POST | `/api/bookings` | CUSTOMER | Tạo booking: `{packageId, scheduledAt, address, description}`; package phải APPROVED ở Catalog, provider phải được duyệt đúng category qua Profile; chặn chồng slot `[scheduledAt, endAt)`. Booking mở thứ hai cùng category/customer có status `PENDING_ADMIN_REVIEW`; lần ba bị chặn. Category ID lấy từ package snapshot và không phụ thuộc danh sách cố định. |
| GET | `/api/bookings/mine` | CUSTOMER/PROVIDER | Lịch sử booking theo tài khoản hiện tại. |
| PATCH | `/api/provider/bookings/{bookingId}/status` | PROVIDER được gán | Body `{status}`; chuyển trạng thái hợp lệ theo state machine (`REQUESTED` -> `ACCEPTED`/`REJECTED`, `ACCEPTED` -> `COMPLETED`). |
| PATCH | `/api/bookings/{bookingId}/cancel` | CUSTOMER/PROVIDER/ADMIN | Hủy lịch hẹn khi chưa hoàn thành; body `{reason}`; chuyển trạng thái sang `CANCELLED` và phát sự kiện `BookingCancelled`. |
| GET | `/api/admin/bookings` | ADMIN | Tra cứu toàn bộ lịch hẹn hệ thống (phân trang `page`, `size`, lọc tùy chọn theo `status`). |
| GET | `/api/admin/bookings/{bookingId}/review-context` | ADMIN | Lấy booking đang chờ và booking mở trước đó cùng customer/category để đối chiếu trước quyết định; endpoint chỉ dành cho Admin. |
| PATCH | `/api/admin/bookings/{bookingId}/review` | ADMIN | Body `{decision: "APPROVE" | "REJECT"}` cho booking `PENDING_ADMIN_REVIEW`; approve chuyển về `REQUESTED`, reject chuyển `REJECTED`; lưu account ID và thời điểm Admin quyết định. |
| GET | `/internal/bookings/{bookingId}/review-eligibility?reviewerAccountId=...&reviewerRole=...` | Service API key | Review xác minh booking COMPLETED, người tham gia và target role/ID; không qua Gateway. |

Response booking có `packageId`, `packageName`, `packagePrice`, `packageDurationMinutes`, `scheduledAt`, `endAt`, `cancelReason` cùng category/provider/customer snapshots. Trạng thái gồm `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED`, `REJECTED`, `COMPLETED`, `CANCELLED`; chuyển sang COMPLETED tạo `BookingCompleted` và CANCELLED tạo `BookingCancelled` qua outbox. Booking pending được tính vào quota và giữ slot đến khi được Admin xử lý hoặc khách hủy. Admin có thể tra cứu và review qua `/api/admin/bookings`. Khoảng slot dùng `[scheduledAt, endAt)`; timezone/boundaries và complaint workflow/visibility vẫn còn mở (OQ-005/010/017).

Booking dùng `BOOKING_PROFILE_API_KEY` khi gọi Profile, `BOOKING_CATALOG_API_KEY` khi gọi Catalog; giá trị này phải trùng với `CATALOG_BOOKING_API_KEY` ở Catalog. `REVIEW_BOOKING_API_KEY` bảo vệ internal review-eligibility endpoint và phải được cấu hình cùng giá trị ở cả Review lẫn Booking.
