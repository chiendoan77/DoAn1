# Database overview

Compose runs one MySQL 8.0 server with six service-owned schemas:

- `doan1_identity` — Identity.
- `doan1_profile` — Profile.
- `doan1_catalog` — Catalog.
- `doan1_booking` — Booking.
- `doan1_review` — Review.
- `doan1_notification` — Notification.

Each service connects with its own `*_DB_USERNAME` and password. `docker/mysql/init/003-create-service-users.sh` grants `ALL PRIVILEGES` only on that service's schema so Flyway can run DDL; service accounts receive no grants on other schemas. Applications do not query across schemas or use cross-service foreign keys. Payment and Marketplace have no database schema.

`backup-service` is operational infrastructure, not a domain service. Its separate `MYSQL_BACKUP_USERNAME` can read the six schemas and has the MySQL metadata/binlog privileges required for backup; it does not perform business queries. Treat this as a deliberate backup-only exception, not as permission for one application service to read another service's data.

All six schemas use Flyway and Hibernate `ddl-auto: validate`; backend integration tests use H2. The MySQL bootstrap scripts create schemas/users for a newly initialized data directory; they are not Flyway migrations. Existing volumes may need the documented one-time account/bootstrap procedure. Booking baseline/upgrade should be rehearsed against a backup before rollout; production migration rehearsal has not been verified.

Containers connect to MySQL on port `3306` over the Docker network. A host mapping, when enabled, is loopback-only and configured by `MYSQL_PORT`. See [data ownership](./data-ownership.md), [entity relationships](./entity-relationship.md) and [Deployment Guide](../DEPLOYMENT_GUIDE.md).
