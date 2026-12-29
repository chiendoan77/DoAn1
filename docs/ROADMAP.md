# Roadmap

This roadmap was reconciled with implementation status on 2026-12-20. It is not approval to implement unresolved policies.

## Completed slices

- Identity RS256 auth, email verification (8-digit code, BCrypt hash), password reset (SMTP opt-in), account lockout, refresh/revoke and account status/audit.
- API Gateway public routing, RS256 verification, auth rate limiting, security headers and internal Actuator port separation.
- Profile customer/provider ownership, approval/suspension, multi-category requests with independent approval, R2 image upload (JPEG/PNG/WebP), rating projection and reconciliation with Review. The Marketplace import path was removed under DEC-018.
- Catalog dynamic categories, provider packages, moderation, archive history, provider suspension projection, Flyway and RabbitMQ transactional outbox.
- Booking package/price snapshots, Flyway, `BookingCompleted`/`BookingCancelled` outbox, cancellation, slot/quota checks and Admin hold/review for a customer's second open booking.
- Review eligibility via Booking, public reads of visible reviews, author edits, Admin moderation and audit, and outbox events for submissions, edits and visibility changes.
- Notification in-app inbox for package/provider/booking events and opt-in SMTP delivery. [Verified package approvals in the provider inbox](./WEB_VERIFICATION_2026-12-29.html#retest-05).
- Java `backup-service` (full backup, binlog archive, in-memory log buffer, manual restore drill, PITR restore to `mysql-recovery`, and primary/recovery data compare) with Admin UI tabs.
- Frontend design system tokens/contrast tests, fixed Admin sidebar + mobile menu, shared UI (`PageHeader`, `Tabs`, `EmptyState`, `ResponsiveTable`, `SafeImage`), provider/admin package workflows, notification list and `/admin/backups` PITR UI.
- Full-stack Playwright smoke E2E (register → Mailpit verify → login → booking) and Prometheus/Grafana/Jaeger Compose configuration. The [manual browser run](./WEB_VERIFICATION_2026-12-29.html) also covers completion, cancellation, reviews and Admin decisions.

## Next, subject to acceptance criteria

1. **Data transition & backup hardening:** verify remaining per-schema MySQL user privileges on existing volumes; evaluate R2 Object Lock/versioning and persistent backup audit/alerting.
2. **Tests:** finish cross-service Pact contracts; expand browser E2E beyond register→booking (completion → review/notification, admin flows); triage `npm ci` advisories; re-measure JaCoCo coverage after recent backend changes.
3. **Operations:** verify real R2 upload, production Gmail SMTP, Prometheus scraping, Grafana dashboards, Jaeger traces, centralized logs, CI/staging, production secrets and backend/production k6 benchmarks.
4. **Booking:** confirm slot interval timezone/boundaries and complaint workflow/context; define reschedule policy and booking status history.
5. **Notification:** add Push/SMS adapters and preferences/consent only after approval.

Payment methods, slot timezone/boundaries, production infrastructure, notification channels, complaint workflow and reschedule policy remain open. See [DEVELOPMENT_STATUS](./DEVELOPMENT_STATUS.md) and [open questions](./requirements/open-questions.md).

## Kế hoạch: Payment (deferred)

Payment service, API, schema, provider adapter and lifecycle are not implemented. The prior multi-adapter direction is a planning constraint only; do not treat sample routes or schemas as a public contract. Resume this work only after an explicit request and decisions on:

- Provider/method selection, when payment occurs, amount/currency source, capture, partial payment, retry/timeout, refund, reconciliation and settlement.
- Transaction state machine, idempotency semantics, callback signature/secret per provider, duplicate handling, audit/retention and Admin operations.
- Whether payment status needs an outbox/event and how it coordinates with Booking; design any saga and recovery before implementation.

Security constraints for future design: never store raw PAN/CVV or plaintext provider secrets; prefer hosted/tokenized checkout; never trust a browser redirect as proof of payment; validate amount and booking ownership against trusted server-side data. Provider adapters must be independently configurable so failure or addition of one adapter does not disable others. Define callback, idempotency, timeout and adapter conformance tests before exposing an API.
