# Notification Service

Notification consumes Catalog package lifecycle, provider profile/category decisions, `BookingCompleted` and `BookingCancelled` events, stores an idempotent in-app inbox, and exposes the current user's messages. Category approval/rejection notifications include the Admin reason when present. It runs on port 8087 and owns schema `doan1_notification`. It does not own package, profile, review, booking, or payment data.

The RabbitMQ consumers use outbox-backed events and idempotent event IDs. Email is opt-in via `NOTIFICATION_EMAIL_ENABLED`; recipient addresses are fetched from Identity through a service-key-protected internal API, and delivery uses SMTP with a bounded retry. SMTP delivery is best-effort: a final failure is logged and the inbox notification remains available. Push, SMS and templating are not implemented. Flyway manages the schema and Hibernate uses `ddl-auto: validate`.
