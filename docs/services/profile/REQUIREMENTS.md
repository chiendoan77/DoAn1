# Profile requirements and status

## Đã triển khai

- Provider profile, category associations, application/update, Admin approval; provider owners can edit their name, contact phone and image. Profile changes return to `PENDING` for reapproval.
- Provider phone is stored as nullable data for existing rows and returned only from the authenticated owner's profile API; public provider responses omit it.
- Provider suspension và public/internal availability checks.
- Provider eligibility API cho Catalog và Booking provider lookup.
- Provider category requests have no provider-side count limit; Catalog validates each category as active, while Profile stores per-category moderation status and rejection reason. Additional requests do not reset profile or existing approved category status; pending requests can be withdrawn and rejected requests can be resubmitted.
- Admin category-request queue/decision writes audit and transactional outbox events; Notification consumes approval/rejection decisions.
- Admin provider profile approval/rejection writes the notification event to the transactional outbox in the same transaction as the decision and audit record.
- Customer profile CRUD for display name, phone and default address.
- Customer avatar and provider profile image uploads through authenticated Profile endpoints; only JPEG/PNG/WebP up to 5 MB are accepted and the stored public URL is written through existing profile APIs.
- Rating projection consumes `ReviewSubmitted` idempotently by review ID.
- Import legacy provider profiles qua API thay vì database access chéo service.

## Chưa triển khai

- Automated recovery/monitoring for event processing beyond RabbitMQ retries and DLQ.
- mTLS/service-specific auth token.
- Audit history for all profile administrative operations beyond provider decisions.
