# Notification API

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/notifications/mine` | Authenticated user | Danh sách notification của account hiện tại; ADMIN nhận notification theo role ADMIN. |

Response fields: `id`, `eventType`, nullable `packageId`, nullable `relatedId`/`relatedType` (`PACKAGE` or `BOOKING`), `message`, `createdAt`. Gateway xác minh JWT; service lấy recipient từ event và không nhận recipient ID từ request.

Không có API đánh dấu đã đọc/xóa notification. `BookingCompleted`, `BookingCancelled`, `ProviderApproved`, `ProviderRejected` và package lifecycle events đều ghi nhận thông báo vào inbox trong hệ thống. Ngoài ra, Notification Service tích hợp interface `NotificationChannel` (gồm kênh `EmailNotificationChannel`) hỗ trợ chuyển tiếp thông báo ra ngoài ứng dụng qua email (bật/tắt bằng biến môi trường `NOTIFICATION_EMAIL_ENABLED`, tương thích sandbox MailHog).
