# Notification API

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/notifications/mine` | Authenticated user | Danh sách notification của account hiện tại; ADMIN nhận notification theo role ADMIN. |

Response fields: `id`, `eventType`, nullable `packageId`, nullable `relatedId`/`relatedType` (`PACKAGE` or `BOOKING`), `message`, `createdAt`. Gateway xác minh JWT; service lấy recipient từ event và không nhận recipient ID từ request.

Không có API đánh dấu đã đọc/xóa notification. `BookingCompleted`, `BookingCancelled`, `ProviderApproved`, `ProviderRejected` và package lifecycle events đều ghi nhận thông báo vào inbox trong hệ thống. Khi `NOTIFICATION_EMAIL_ENABLED=true`, Notification lấy riêng địa chỉ email từ Identity qua API nội bộ `GET /internal/accounts/{accountId}/email` với `NOTIFICATION_IDENTITY_API_KEY`, sau đó gửi nội dung dạng plain text qua SMTP. SMTP được thử tối đa 3 lần tổng cộng (mặc định chờ 250 ms tăng dần); lỗi cuối được ghi log mà không kèm địa chỉ email và không làm mất inbox notification. Email không có durable outbox/retry sau lần xử lý đó; push/SMS chưa triển khai.
