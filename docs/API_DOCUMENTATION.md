# API reference

## Entry point

Public API base URL on local Compose: `http://localhost:8080` (API Gateway). Browser UI uses the Next.js BFF; external clients call Gateway, not service ports. Paths are not versioned with `/v1`. Gateway does not expose `/internal/**`.

## OpenAPI and Swagger UI (development only)

Backend services expose `/v3/api-docs` and `/swagger-ui/index.html` only with profile `dev`. These are development URLs, not public API entry points; do not enable the profile in production. Compose publishes service ports to the host on loopback for local debugging, except Backup, whose port remains internal to the Docker network.

| Service | Port | OpenAPI JSON | Swagger UI |
|---|---:|---|---|
| Identity | 8081 | `http://localhost:8081/v3/api-docs` | `http://localhost:8081/swagger-ui/index.html` |
| Profile | 8085 | `http://localhost:8085/v3/api-docs` | `http://localhost:8085/swagger-ui/index.html` |
| Catalog | 8086 | `http://localhost:8086/v3/api-docs` | `http://localhost:8086/swagger-ui/index.html` |
| Booking | 8083 | `http://localhost:8083/v3/api-docs` | `http://localhost:8083/swagger-ui/index.html` |
| Review | 8088 | `http://localhost:8088/v3/api-docs` | `http://localhost:8088/swagger-ui/index.html` |
| Notification | 8087 | `http://localhost:8087/v3/api-docs` | `http://localhost:8087/swagger-ui/index.html` |
| Backup | 8090 (Docker network only) | Not published to host by Compose | Not published to host by Compose |

## Route summary

Public route prefixes pass through Gateway to the service that owns the workflow. Role and resource ownership are checked by that service.

| Owner | Main public route prefixes | Access |
|---|---|---|
| Identity | `/api/auth/**`, `/api/me`, `/api/admin/users/**` | Auth endpoints public; account endpoints require login/ADMIN. |
| Profile | `/api/services/**/providers/**`, `/api/services/providers/**`, `/api/customer/profile/**`, `/api/provider/profile/**`, `/api/provider/applications/**`, `/api/admin/providers/**` | Public lookup; profile/admin operations require CUSTOMER, PROVIDER or ADMIN as applicable. |
| Catalog | `/api/catalog/**`, `/api/services/categories`, `/api/provider/packages/**`, `/api/admin/categories/**`, `/api/admin/packages/**` | Public browse; package operations require PROVIDER (owner for existing packages) or ADMIN as applicable. |
| Booking | `/api/bookings/**`, `/api/provider/bookings/**`, `/api/admin/bookings/**` | CUSTOMER/participant, assigned PROVIDER or ADMIN. |
| Review | `/api/reviews/**`, `/api/admin/reviews/**` | All routes require a Bearer JWT at the Gateway (including `GET /api/reviews/target/{id}`); write operations require a participant, moderation requires ADMIN. |
| Notification | `/api/notifications/**` | Authenticated account. |
| Backup | `/api/admin/backups/**` | ADMIN. |

Backup recovery exposes PITR restore to the recovery instance through `POST /api/admin/backups/restore`. Restore directly to the primary MySQL instance is not supported.

### Backup Admin endpoints

| Method | Route | Response |
|---|---|---|
| `GET` | `/api/admin/backups/logs?after={seq}` | Nhật ký trong bộ nhớ: `{entries,lastSeq,bufferStartSeq}`; `Cache-Control: no-store`. |
| `POST` | `/api/admin/backups/drill` | `202` `{jobId,status}`; body tùy chọn `{backupId}`. Kết quả chi tiết xem `GET /drill/latest`. |
| `GET` | `/api/admin/backups/drill/latest` | `{drillId,status,startedAt,finishedAt,durationMs,backupFile,steps,failureReason?}`. |
| `POST` | `/api/admin/backups/restore` | `202` `{jobId,status}`; body `{backupId,targetTime,target:"recovery",confirmed:true}`. |
| `POST` | `/api/admin/backups/compare` | `200` `{schema,comparedAt,tables}`; body `{schema,tables?}`. |

Các route này yêu cầu role `ADMIN`. `after` không phải số hoặc âm trả `VALIDATION_FAILED`, tác vụ trùng trả `CONFLICT`, schema không tồn tại trả `NOT_FOUND`.

API lỗi dùng RFC 7807: phản hồi giữ `status` và `detail`, có `code`, và có `errors` kiểu map field → message khi validation thất bại. Các mã gồm `VALIDATION_FAILED`, `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`, `METHOD_NOT_ALLOWED`, `UNSUPPORTED_MEDIA_TYPE`, `NOT_ACCEPTABLE`, `PAYLOAD_TOO_LARGE`, `CONFLICT`, `DUPLICATE_IDENTITY`, `RATE_LIMITED`, `UPSTREAM_UNAVAILABLE`, `INTERNAL_ERROR`, `BOOKING_SLOT_TAKEN`, `BOOKING_QUOTA_EXCEEDED`, `INVALID_STATE`, `ACCOUNT_LOCKED`, `EMAIL_NOT_VERIFIED` nếu mã có tình huống code thật sự.

There is no Marketplace or Payment service/API in the current backend. Payment lifecycle and saga are deferred; `/api/payments/**` is not a supported contract.

## Internal service calls

Internal HTTP endpoints are server-to-server only, require the relevant `X-Service-Api-Key`, and are not routed through Gateway.

| Caller → owner | Purpose |
|---|---|
| Booking → Catalog/Profile | Validate package/category and provider eligibility before creating a booking. |
| Review → Booking | Verify completed-booking reviewer/target eligibility. |
| Profile → Identity/Catalog | Check account status and category state. |
| Catalog → Profile | Check provider eligibility for a category. |
| Notification → Identity | Read recipient email only when optional SMTP delivery is enabled. |

Transactional outbox events are asynchronous integrations, not HTTP endpoints: Catalog package lifecycle, Profile provider decisions, Booking completion/cancellation and Review submission. Notification consumes supported package/provider/booking events; Profile consumes `ReviewSubmitted`.

## Contract conventions

- Protected API: `Authorization: Bearer <accessToken>`; JWT uses RS256, issuer and audience. Admin routes require role `ADMIN`; service owner remains authoritative for ownership.
- JSON requests use `Content-Type: application/json`. Internal API keys and tokens must not be sent to browser code.
- Domain-service exception handlers use Spring `ProblemDetail` enriched with `code` (UPPER_SNAKE_CASE error code) and optional `errors` map for validation. Treat HTTP status and `code` as authoritative.
- Pagination is endpoint-specific: `page` is zero-based; endpoints may use `size` or `limit`. Shared pagination handling normalizes negative pages to `0` and sizes to `1–100`; provider browse is additionally capped at 12. Catalog package queries reject invalid page/size values with HTTP 400. Consult the OpenAPI/service README for each route.
- Public errors, state transitions and optional fields are defined by the owning service. Route presence alone is not evidence that an unimplemented workflow is supported.

See the [API Integration Guide](./API_INTEGRATION_GUIDE.md) for client setup and examples, and the [service README files](./services) for owner-specific routes and rules.
