# Notification architecture

Notification listens to durable queues for Catalog package lifecycle, provider profile/category decisions, `BookingCompleted`, and `BookingCancelled` events. Consumers retry failures three times, then route exhausted messages to their dead-letter queues.

Consumers store event IDs uniquely in the service database; duplicate deliveries do not create duplicate inbox rows. The inbox notification is persisted before optional email dispatch.

SMTP email is opt-in via `NOTIFICATION_EMAIL_ENABLED` and uses Identity's internal email lookup. Delivery retries up to three times, but is best-effort after those attempts; the inbox notification remains available if SMTP fails. Push, SMS, templating, `ReviewSubmitted`, `PaymentSucceeded`, and read state are not implemented.
