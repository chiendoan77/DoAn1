# Service boundaries

| Deployable | Ownership / responsibility | Persistence or integration | Admin responsibility |
|---|---|---|---|
| API Gateway | Public routing and JWT RS256 verification | No domain database; internal routes are not exposed | None |
| Identity | Accounts, credentials, roles, status and audit | `doan1_identity`; Identity signs JWTs | Account listing/status |
| Profile | Customer/provider profile, approval/suspension, category moderation and rating projection | `doan1_profile`; REST to Identity, Catalog and Review. Review event consumer and Profile outbox | Provider/category decisions |
| Catalog | Categories, packages, prices and moderation | `doan1_catalog`; Profile eligibility API, suspension events and package outbox | Category and package management |
| Booking | Booking state, snapshots, slot/quota decisions | `doan1_booking`; REST to Catalog/Profile; booking outbox | Query/review pending booking |
| Review | Review content, edit and moderation | `doan1_review`; Booking eligibility; Review outbox | Review moderation |
| Notification | In-app notifications and optional email | `doan1_notification`; RabbitMQ consumers; Identity email lookup | No separate admin portal |
| Backup Service | Full backup, binlog archive and PITR operations | Dedicated backup account/state volume, R2 and isolated recovery MySQL | Admin operations through Gateway |

The six domain services and Gateway are application components in the Maven reactor. Backup Service is operational infrastructure, not a business microservice; it remains in the reactor for shared build, CI and image pipelines. `marketplace-service` and `payment-service` were removed; Marketplace refers only to frontend screens.

Each of the six domain services owns its schema on one MySQL server. Services exchange data through APIs/DTOs or events and do not query another service's schema. Backup uses a dedicated operational credential for backups, not domain queries. See the [repository tree](../../README.md), [DEVELOPMENT_STATUS](../DEVELOPMENT_STATUS.md) and [data ownership](../database/data-ownership.md).
