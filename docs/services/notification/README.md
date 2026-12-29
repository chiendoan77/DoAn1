# Notification Service

## Vai trò và ranh giới

Notification nhận integration events, tạo in-app inbox idempotent và trả notification của account hiện tại. Không sở hữu package, profile, booking, review hay payment state. Chạy port 8087, schema `doan1_notification`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/notifications/mine` | Đã đăng nhập | ADMIN nhận thông báo của vai trò ADMIN. Người dùng khác nhận thông báo theo mã tài khoản trong JWT. |
| `GET /internal/accounts/{accountId}/email` | Notification API key tại Identity | Lookup email khi outbound SMTP được bật; endpoint thuộc Identity, không qua Gateway. |

Contracts/OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Notification sở hữu schema `doan1_notification`, quản lý bằng Flyway; Hibernate dùng `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `notifications` | Event ID duy nhất, recipient account/role, event type, liên kết package và message. |

`event_id` unique để deduplicate redelivery. Flyway V3 mở rộng `related_type` lên 32 ký tự để lưu đầy đủ `PROVIDER_CATEGORY` (17 ký tự). Read state, delivery status và template chưa có.

## Sự kiện

Notification tiêu thụ package lifecycle, `ProviderDecisionEvent`, `BookingCompletedEvent` và `BookingCancelledEvent`. Consumers retry có giới hạn, sau đó DLQ; event IDs được ghi nhận để delivery lặp không tạo duplicate inbox. `ReviewSubmitted` và payment events chưa được tiêu thụ.

## Quy tắc nghiệp vụ riêng

- Khi hoàn thành lịch, mỗi bên nhận một thông báo. Khi khách hủy, thông báo đến nhà cung cấp. Khi nhà cung cấp hủy, thông báo đến khách. `BookingCancelledConsumer` hiện cũng xếp trường hợp Admin hủy vào nhánh nhà cung cấp. Xem [hạn chế đã biết](../../KNOWN_LIMITATIONS.md).
- `PackageApproved`, `PackageRejected` và `PackageDeactivated` dùng `providerAccountId` cho hộp thư và tra cứu email. `providerId` là mã hồ sơ. `PackageSubmitted` và `PackageResubmitted` vẫn gửi đến Admin. [Kiểm chứng hộp thư](../../WEB_VERIFICATION_2026-12-29.html#retest-05).
- Cần triển khai đồng bộ Catalog và Notification. Với sự kiện cũ gửi nhà cung cấp thiếu `providerAccountId`, consumer báo lỗi để retry rồi chuyển DLQ. Không dùng mã hồ sơ làm mã tài khoản. Các thông báo đã lưu sai người nhận trước bản sửa chưa được chuyển lại.
- SMTP email là opt-in, best-effort và có tối đa 3 lần thử. Chỉ gửi sau khi giao dịch lưu inbox đã commit. Rollback không gửi email. Nếu worker dừng sau commit, email có thể chưa được gửi vì chưa có hàng đợi gửi lại riêng.
- Email recipient được lấy từ Identity internal API; log không chứa địa chỉ email.
- Không có API mark-read/delete; Push, SMS, templates, preferences và durable retry riêng cho email chưa triển khai.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `NOTIFICATION_IDENTITY_API_KEY`, RabbitMQ và tùy chọn `NOTIFICATION_EMAIL_ENABLED`/SMTP. Xem `.env.example`; SMTP phải được cấu hình rõ trước khi bật.
