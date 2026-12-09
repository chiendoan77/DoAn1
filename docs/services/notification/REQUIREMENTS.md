# Notification requirements and status

## Đã triển khai

- Consume Catalog package lifecycle events asynchronously.
- Consume `BookingCompleted` and create inbox notifications for customer and provider.
- Retry then DLQ for exhausted event failures.
- Persist in-app notifications with event-ID idempotency.
- Optional SMTP email for supported notifications, with a bounded retry and inbox fallback.
- Authenticated `/api/notifications/mine` read path.

## Chưa triển khai

- Durable retry/outbox for email delivery after bounded SMTP attempts; push, SMS, templates and delivery status.
- Read/unread state, pagination and delete/archive API.
- Review/payment event subscriptions and outbound push/SMS.
- Outbound notification preferences and channel consent.
