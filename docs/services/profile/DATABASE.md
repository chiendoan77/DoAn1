# Profile database

Profile owns schema `doan1_profile`, managed by Flyway; Hibernate uses `ddl-auto: validate`.

| Table | Data |
|---|---|
| `provider_profiles` | Identity account reference, display/profile fields including nullable contact phone, approval status, rejection reason, suspension, rating, review count, demo flag and version. |
| `provider_profile_categories` | Category code plus `PENDING`/`APPROVED`/`REJECTED`, rejection reason, request/review timestamps and reviewer account reference. No FK to Catalog. |
| `provider_rating_reviews` | Unique review ID, provider ID, rating and event time; supports idempotent rating projection. |
| `customer_profiles` | Account reference, display name, phone, default address, optional HTTPS avatar URL and update time. |
| `profile_outbox_events` | Provider profile/category decision events, JSON payload, publish status and timestamps; stored in the same transaction as the decision/audit. |

Account/provider/review IDs are references only; there are no foreign keys into other service schemas. Review content/comment remains in Review service and is not copied into Profile.

Migration V4 adds the optional customer avatar URL without changing existing profile data. Migration V5 adds `rejection_reason` to `provider_profiles` to record Admin rejection feedback. Legacy provider data is imported through Marketplace's internal API when Profile has no profiles. Rating projection is updated from RabbitMQ `ReviewSubmitted` events. Profile never queries another service's database.

Migration V7 adds nullable `provider_profiles.phone_number`. Existing provider rows are not backfilled because Profile did not previously own a provider phone number. For legacy profiles without this value, the frontend can use the registered Identity account phone for package requests without writing it to Profile or changing approval status; explicitly editing and saving the profile still follows the reapproval rule. Profile phone data is returned only by the owner-authenticated provider profile endpoints, not public provider DTOs.

Migration V8 adds per-category moderation metadata and backfills existing associations as `APPROVED` when their profile is approved, otherwise `PENDING`. Migration V9 creates the Profile transactional outbox used for provider profile and category decisions.
