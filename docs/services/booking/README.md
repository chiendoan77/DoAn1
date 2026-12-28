# Booking Service

## Vai trò và ranh giới

Booking sở hữu booking records, status hiện tại và snapshot về package/participants. Chạy port 8083, schema `doan1_booking`; không truy cập database Catalog/Profile/Identity.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `POST /api/bookings`, `GET /api/bookings/mine` | CUSTOMER / participant | Tạo booking và xem lịch sử thuộc account hiện tại. |
| `PATCH /api/provider/bookings/{id}/status` | PROVIDER được gán | Chuyển status theo state machine. |
| `PATCH /api/bookings/{id}/cancel` | Participant / ADMIN | Hủy booking chưa hoàn tất. |
| `/api/admin/bookings/**` | ADMIN | Tra cứu, review-context và approve/reject booking đang chờ. |
| `GET /api/admin/bookings/pending-count` | ADMIN | Số lịch ở trạng thái `PENDING_ADMIN_REVIEW` trên toàn bộ dữ liệu. |
| `GET /internal/bookings/{id}/review-eligibility` | Review API key | Xác minh COMPLETED, participant và target; không qua Gateway. |

Route contracts và OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Booking sở hữu schema `doan1_booking`, Flyway và Hibernate `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `bookings` | Participant/category/package references, snapshots, thời gian, địa chỉ, status và Admin review metadata. |
| `booking_creation_locks` | Serialize booking creation theo customer/category và provider schedule. |
| `booking_outbox_events` | Các sự kiện hoàn tất, hủy, vào và rời hàng chờ duyệt cùng trạng thái phát. |

ID từ service khác chỉ là tham chiếu/snapshot, không có foreign key xuyên schema. Cần dry-run migration baseline trên bản sao dữ liệu trước rollout.

## Sự kiện

Booking ghi `BookingCompletedEvent`, `BookingCancelledEvent` và `BookingAdminReviewEvent` vào outbox cùng giao dịch với thay đổi trạng thái. Notification nhận qua RabbitMQ.

Trên routing key `booking.admin-review`, `BookingPendingAdminReview` tạo thông báo cho Admin khi lịch thứ hai vào hàng chờ. `BookingAdminReviewClosed` báo thay đổi khi Admin duyệt, từ chối hoặc lịch chờ bị hủy. Hủy vẫn phát sự kiện riêng cho người tham gia. Payload duyệt chỉ chứa mã sự kiện, loại, mã lịch, trạng thái và thời điểm.

## Quy tắc nghiệp vụ riêng

- Tạo booking lấy package đã duyệt và snapshot từ Catalog, xác minh provider/category qua Profile; tên category lấy từ Catalog do Catalog sở hữu dữ liệu này. Các lần gọi HTTP hoàn tất trước khi `BookingCreationService.reserve` mở giao dịch. Khóa, kiểm tra trùng, quota, overlap và lưu booking vẫn cùng giao dịch.
- Chặn slot overlap theo khoảng `[scheduledAt, endAt)`. Tối đa hai booking mở cho cùng customer/category; booking thứ hai thành `PENDING_ADMIN_REVIEW`, lần ba bị chặn.
- Open statuses là `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED`; pending giữ quota/slot đến khi Admin quyết định hoặc khách hủy. Approve thành `REQUESTED`; reject thành `REJECTED`.
- Provider chỉ xử lý booking được gán; Review eligibility yêu cầu trạng thái COMPLETED và đúng participant.
- Timezone/boundaries, reschedule, complaint workflow và status history riêng chưa được xác nhận/triển khai. Payment integration chưa có.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `BOOKING_PROFILE_API_KEY`, `BOOKING_CATALOG_API_KEY`, `REVIEW_BOOKING_API_KEY` và RabbitMQ. Xem `.env.example`; keys server-to-server không gửi xuống frontend.
