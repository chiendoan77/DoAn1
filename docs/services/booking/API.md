# Booking API

Public API đi qua Gateway. Mọi endpoint trừ internal review eligibility yêu cầu xác thực đúng role; provider chỉ có thể cập nhật booking được gán cho tài khoản đó.

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| POST | `/api/bookings` | CUSTOMER | Tạo booking: `{packageId, scheduledAt, address, description}`; package phải APPROVED ở Catalog, provider được xác minh qua Profile; chặn chồng slot [scheduledAt, endAt) và giới hạn 2 booking mở/category. |
| GET | `/api/bookings/mine` | CUSTOMER/PROVIDER | Lịch sử booking theo tài khoản hiện tại. |
| PATCH | `/api/provider/bookings/{bookingId}/status` | PROVIDER được gán | Body `{status}`; chuyển trạng thái hợp lệ theo state machine (`REQUESTED` -> `ACCEPTED`/`REJECTED`, `ACCEPTED` -> `COMPLETED`). |
| PATCH | `/api/bookings/{bookingId}/cancel` | CUSTOMER/PROVIDER/ADMIN | Hủy lịch hẹn khi chưa hoàn thành; body `{reason}`; chuyển trạng thái sang `CANCELLED` và phát sự kiện `BookingCancelled`. |
| GET | `/api/admin/bookings` | ADMIN | Tra cứu toàn bộ lịch hẹn hệ thống (phân trang `page`, `size`, lọc tùy chọn theo `status`). |
| GET | `/internal/bookings/{bookingId}/review-eligibility?reviewerAccountId=...&reviewerRole=...` | Service API key | Review xác minh booking COMPLETED, người tham gia và target role/ID; không qua Gateway. |

Response booking có `packageId`, `packageName`, `packagePrice`, `packageDurationMinutes`, `scheduledAt`, `endAt`, `cancelReason` cùng category/provider/customer snapshots. Trạng thái: `REQUESTED`, `ACCEPTED`, `REJECTED`, `COMPLETED`, `CANCELLED`; chuyển sang COMPLETED tạo `BookingCompleted` và CANCELLED tạo `BookingCancelled` qua outbox. Admin có thể tra cứu toàn bộ booking qua `/api/admin/bookings`. Quota 2 booking mở/category và chặn chồng khung giờ slot overlap đã được triển khai đầy đủ.

Booking dùng `BOOKING_PROFILE_API_KEY` khi gọi Profile, `BOOKING_CATALOG_API_KEY` khi gọi Catalog; giá trị này phải trùng với `CATALOG_BOOKING_API_KEY` ở Catalog. `REVIEW_BOOKING_API_KEY` bảo vệ internal review-eligibility endpoint.
