# Booking Service

## Vai trò và ranh giới

Booking sở hữu booking records, status hiện tại và snapshot về package/participants. Chạy port 8083, schema `doan1_booking`; không truy cập database Catalog/Profile/Identity.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `POST /api/bookings`, `GET /api/bookings/mine` | CUSTOMER / participant | Tạo booking và xem lịch sử thuộc account hiện tại. |
| `PATCH /api/provider/bookings/{id}/status` | PROVIDER được gán | Chuyển status theo state machine. |
| `PATCH /api/bookings/{id}/cancel` | Khách đặt, nhà cung cấp được gán hoặc ADMIN | Hủy khi còn mở. Có thể bỏ body hoặc gửi `reason` tối đa 500 ký tự. |
| `/api/admin/bookings/**` | ADMIN | Tra cứu, review-context và approve/reject booking đang chờ. |
| `GET /internal/bookings/{id}/review-eligibility` | Review API key | Xác minh COMPLETED, participant và target; không qua Gateway. |

Route contracts và OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Booking sở hữu schema `doan1_booking`, Flyway và Hibernate `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `bookings` | Participant/category/package references, snapshots, thời gian, địa chỉ, status và Admin review metadata. |
| `booking_creation_locks` | Serialize booking creation theo customer/category và provider schedule. |
| `booking_outbox_events` | `BookingCompleted`/`BookingCancelled` events và trạng thái publish. |

ID từ service khác chỉ là tham chiếu/snapshot, không có foreign key xuyên schema. Cần dry-run migration baseline trên bản sao dữ liệu trước rollout.

## Sự kiện

Booking ghi `BookingCompletedEvent` và `BookingCancelledEvent` vào outbox; RabbitMQ delivery được Notification tiêu thụ. Outbox row nằm cùng transaction với thay đổi trạng thái.

## Quy tắc nghiệp vụ riêng

- Tạo booking lấy package đã duyệt và snapshot từ Catalog, xác minh provider/category qua Profile; tên category lấy từ Catalog do Catalog sở hữu dữ liệu này. Các lần gọi HTTP hoàn tất trước khi `BookingCreationService.reserve` mở giao dịch. Khóa, kiểm tra trùng, quota, overlap và lưu booking vẫn cùng giao dịch.
- Chặn slot overlap theo khoảng `[scheduledAt, endAt)`. Tối đa hai booking mở cho cùng customer/category; booking thứ hai thành `PENDING_ADMIN_REVIEW`, lần ba bị chặn.
- `REQUESTED`, `PENDING_ADMIN_REVIEW` và `ACCEPTED` đều giữ chỗ và hạn mức. Admin duyệt lịch chờ sẽ chuyển sang `REQUESTED` và vẫn giữ chỗ. Từ chối, hủy hoặc hoàn thành mới giải phóng chỗ và hạn mức.
- Provider chỉ xử lý booking được gán; Review eligibility yêu cầu trạng thái COMPLETED và đúng participant.
- Timezone/boundaries, reschedule, complaint workflow và status history riêng chưa được xác nhận/triển khai. Payment integration chưa có.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `BOOKING_PROFILE_API_KEY`, `BOOKING_CATALOG_API_KEY`, `REVIEW_BOOKING_API_KEY` và RabbitMQ. Xem `.env.example`; keys server-to-server không gửi xuống frontend.

Đặt `BOOKING_CATALOG_API_KEY` ở Booking bằng `CATALOG_BOOKING_API_KEY` ở Catalog. Khi Catalog trả 4xx cho truy vấn gói nội bộ, kể cả 401 do hai khóa lệch nhau, `CatalogClient` chuyển thành 400 với thông báo “Gói dịch vụ không còn khả dụng.” Kiểm tra cấu hình của cả hai bên nếu gói vẫn hiển thị.
