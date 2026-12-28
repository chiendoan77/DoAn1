# Notification Service

## Vai trò và ranh giới

Notification nhận integration events, tạo in-app inbox idempotent và trả notification của account hiện tại. Không sở hữu package, profile, booking, review hay payment state. Chạy port 8087, schema `doan1_notification`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/notifications/mine` | Authenticated | ADMIN nhận inbox chung theo vai trò. Tài khoản khác chỉ nhận thông báo của mình. |
| `GET /internal/admin/pending-counts` | ADMIN | Luồng NDJSON nội bộ cho Backup. Không công bố qua Gateway. |
| `GET /internal/accounts/{accountId}/email` | Notification API key tại Identity | Lookup email khi outbound SMTP được bật; endpoint thuộc Identity, không qua Gateway. |

Contracts/OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Notification sở hữu schema `doan1_notification`, quản lý bằng Flyway; Hibernate dùng `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `notifications` | Event ID duy nhất, recipient account/role, event type, liên kết package và message. |

`event_id` unique để deduplicate redelivery. Flyway V3 mở rộng `related_type` lên 32 ký tự để lưu đầy đủ `PROVIDER_CATEGORY` (17 ký tự). Read state, delivery status và template chưa có.

## Sự kiện

Notification tiêu thụ sự kiện gói dịch vụ, `ProviderDecisionEvent`, `BookingCompletedEvent`, `BookingCancelledEvent` và `BookingAdminReviewEvent`. Consumer thử lại có giới hạn, sau đó chuyển vào DLQ. Khóa duy nhất `event_id` ngăn tạo thông báo trùng. `ReviewSubmitted` và sự kiện thanh toán chưa được tiêu thụ.

## Số việc chờ Admin

Queue `notifications.booking.admin-review` nhận routing key `booking.admin-review`. Khi nhận `BookingPendingAdminReview`, Notification ghi một dòng `BOOKING` với `recipient_role=ADMIN` và `recipient_id` rỗng. Các yêu cầu mới từ Profile và Catalog cũng vào inbox chung. Sự kiện đóng việc hoặc rút yêu cầu cập nhật bộ đếm và giữ lịch sử.

Mỗi phiên đăng ký nhận thay đổi trước khi đọc lần đầu. Sau khi giao dịch inbox hoàn tất hoặc nhận tín hiệu đóng việc, Notification đọc lại số hiện tại từ các API ADMIN của Profile, Catalog và Booking, dùng cùng bearer đã xác thực. Biến môi trường tương ứng là `PROFILE_SERVICE_URL`, `CATALOG_SERVICE_URL` và `BOOKING_SERVICE_URL`. Gộp các tín hiệu đến trong khi đang đọc. Chỉ gửi lại khi số thay đổi. Dòng trống giữ kết nối sau 20 giây im lặng, không truy vấn dữ liệu.

Mỗi dòng dữ liệu gồm `providers`, `categories`, `packages`, `bookings`. Nếu thiếu nguồn, luồng đóng để Backup báo số liệu cũ và kết nối lại. Cấu hình hiện tại chạy một instance Notification theo [DEC-034](../../DECISIONS.md#dec-034--websocket-cho-trạng-thái-tác-vụ-và-nhật-ký-admin-backup).

## Quy tắc nghiệp vụ riêng

- Tạo inbox entry từ event recipient; hỗ trợ notification cho customer/provider/Admin theo event.
- SMTP email là opt-in, best-effort và có tối đa 3 lần thử. Chỉ gửi sau khi giao dịch lưu inbox đã commit. Rollback không gửi email. Nếu worker dừng sau commit, email có thể chưa được gửi vì chưa có hàng đợi gửi lại riêng.
- Email recipient được lấy từ Identity internal API; log không chứa địa chỉ email.
- Không có API mark-read/delete; Push, SMS, templates, preferences và durable retry riêng cho email chưa triển khai.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `NOTIFICATION_IDENTITY_API_KEY`, RabbitMQ và tùy chọn `NOTIFICATION_EMAIL_ENABLED`/SMTP. Xem `.env.example`; SMTP phải được cấu hình rõ trước khi bật.
