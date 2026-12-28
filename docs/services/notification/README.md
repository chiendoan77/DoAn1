# Notification Service

## Vai trò và ranh giới

Notification nhận integration events, tạo in-app inbox idempotent và trả notification của account hiện tại. Không sở hữu package, profile, booking, review hay payment state. Chạy port 8087, schema `doan1_notification`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/notifications/mine` | Authenticated | Inbox của account hiện tại; recipient lấy từ event, không nhận từ request. |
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

- Tạo inbox entry từ event recipient; hỗ trợ notification cho customer/provider/Admin theo event.
- SMTP email là opt-in, best-effort và có tối đa 3 lần thử. Chỉ gửi sau khi giao dịch lưu inbox đã commit. Rollback không gửi email. Nếu worker dừng sau commit, email có thể chưa được gửi vì chưa có hàng đợi gửi lại riêng.
- Email recipient được lấy từ Identity internal API; log không chứa địa chỉ email.
- Không có API mark-read/delete; Push, SMS, templates, preferences và durable retry riêng cho email chưa triển khai.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `NOTIFICATION_IDENTITY_API_KEY`, RabbitMQ và tùy chọn `NOTIFICATION_EMAIL_ENABLED`/SMTP. Xem `.env.example`; SMTP phải được cấu hình rõ trước khi bật.
