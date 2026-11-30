# Notification API

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/notifications/mine` | Authenticated user | Danh sách notification của account hiện tại; ADMIN nhận notification theo role ADMIN. |

Response fields: `id`, `eventType`, nullable `packageId`, nullable `relatedId`/`relatedType` (`PACKAGE` or `BOOKING`), `message`, `createdAt`. Gateway xác minh JWT; service lấy recipient từ event và không nhận recipient ID từ request.

Không có API đánh dấu đã đọc/xóa notification. `BookingCompleted`, `BookingCancelled`, `ProviderApproved`, `ProviderRejected` và package lifecycle events đều ghi nhận thông báo vào inbox trong hệ thống. `EmailNotificationChannel` hiện chỉ là placeholder: chưa tra cứu email người nhận từ Identity và chưa gửi SMTP. Bật `NOTIFICATION_EMAIL_ENABLED` chỉ ghi cảnh báo placeholder, không gửi email.
