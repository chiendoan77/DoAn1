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
| Profile | `/api/services/*/providers/**`, `/api/services/providers/**`, `/api/customer/profile/**`, `/api/provider/profile/**`, `/api/provider/applications/**`, `/api/admin/providers/**` | Public lookup; profile/admin operations require CUSTOMER, PROVIDER or ADMIN as applicable. |
| Catalog | `/api/catalog/**`, `/api/services/categories`, `/api/provider/packages/**`, `/api/admin/categories/**`, `/api/admin/packages/**` | Public browse; package operations require PROVIDER (owner for existing packages) or ADMIN as applicable. |
| Booking | `/api/bookings/**`, `/api/provider/bookings/**`, `/api/admin/bookings/**` | CUSTOMER creates a booking (200). Participants can read their history. Assigned providers control progress. Participants and ADMIN may cancel open bookings. |
| Review | `/api/reviews/**`, `/api/admin/reviews/**` | Anonymous `GET /api/reviews/target/{targetId}` returns visible reviews only. `/mine` requires a JWT. Only a participant can submit, only the author can edit a visible review, and only ADMIN can moderate. |
| Notification | `/api/notifications/**` | Authenticated account. |
| Backup | `/api/admin/backups/**` | ADMIN. |

Backup recovery exposes PITR restore to the recovery instance through `POST /api/admin/backups/restore`. Restore directly to the primary MySQL instance is not supported.

### Đánh giá và đối soát

- `GET /api/reviews/target/{targetId}` trả `id`, `reviewerRole`, `targetRole`, `rating`, `comment`, `updatedAt`, `createdAt`. Không trả mã tài khoản người viết hoặc mã lịch hẹn. `GET /api/reviews/mine` yêu cầu đăng nhập.
- `PUT /api/reviews/{reviewId}` nhận `rating` từ 1 đến 5 và `comment` tối đa 1.000 ký tự. Tác giả sửa bài bị ẩn nhận 403. `PATCH /api/admin/reviews/{reviewId}/moderation` bắt buộc `hidden` kiểu boolean, `reason` tùy chọn tối đa 500 ký tự.
- `POST /api/admin/providers/reconciliation` dành cho ADMIN, trả `ratingsProcessed`, `ratingsSkippedMissingProvider` và `suspensionsRepublished`. Xem [Profile](./services/profile/README.md#sự-kiện).

### Lưu trữ gói dịch vụ

| API | Điều kiện và kết quả |
|---|---|
| `DELETE /api/provider/packages/{id}?expectedVersion={version}` | PROVIDER sở hữu gói `DRAFT` hoặc `REJECTED`. Gateway trả 204 khi lưu trữ thành công, 400 khi thiếu phiên bản, 403 khi sai vai trò, 404 khi không thuộc tài khoản, không tồn tại hoặc đã lưu trữ, 409 khi sai trạng thái hoặc phiên bản. |
| `GET /api/admin/packages/{id}/history` | ADMIN nhận lịch sử gồm `action`, `actorId`, `adminId`, `packageVersion`, `reason`, `createdAt`. Khi nhà cung cấp lưu trữ, `action=DELETED`, `actorId` là tài khoản nhà cung cấp và `adminId` là null. Trả 404 nếu không có gói hiển thị và không có lịch sử xóa. |
| `GET /internal/catalog/packages/{id}` | Booking nhận 404 cho gói đã lưu trữ. Yêu cầu tạo lịch hẹn mới bị từ chối với 400, lịch hẹn và giá đã chụp trước đó giữ nguyên. |

Gói đã lưu trữ bị ẩn cả ở danh sách và chi tiết của nhà cung cấp, Admin và khách hàng. Không thể sửa, gửi duyệt hoặc kiểm duyệt lại. Không thêm trạng thái mới cho DTO. [DEC-010](./DECISIONS.md#dec-010--provider-packages-cần-admin-duyệt) phân biệt lưu trữ với ngừng hoạt động.

[WEB-04](./WEB_VERIFICATION_2026-12-29.html#retest-04) xác nhận BFF chuyển tiếp phản hồi `204 No Content` khi lưu trữ gói. Danh sách cập nhật ngay và Admin vẫn tra được lịch sử bằng mã gói.

### Backup Admin endpoints

| Method | Route | Response |
|---|---|---|
| `GET` | `/api/admin/backups` | Danh sách Full trong `content`. |
| `POST` | `/api/admin/backups` | Tạo Full, không cần body. Trả `202` với `jobId` và `status`. |
| `GET` | `/api/admin/backups/binlogs` | Danh sách binlog trong `content`. |
| `GET` | `/api/admin/backups/status` | Trạng thái worker và tác vụ với `Cache-Control: no-store`. Đối chiếu `operationId` với `jobId`, đọc `operationStatus` và `operationError`. |
| `POST` | `/api/admin/backups/binlogs/prepare` | Admin xác nhận `{"confirmed":true}` khi primary còn hoạt động. Thiếu xác nhận trả `400`, bận trả `409`. Trả `202` với `{jobId,status:"RUNNING"}` khi đã nhận yêu cầu. |
| `GET` | `/api/admin/backups/logs?after={seq}` | Nhật ký trong bộ nhớ: `{entries,lastSeq,bufferStartSeq}`; `Cache-Control: no-store`. |
| `POST` | `/api/admin/backups/drill` | Body bắt buộc `{"confirmed":true}`, có thể thêm `backupId`. Trả `202` với `{jobId,status:"RUNNING"}`. Thiếu xác nhận trả `400`. |
| `GET` | `/api/admin/backups/drill/latest` | Trả `NONE`, tác vụ đang chạy hoặc kết quả gần nhất trong trường `status`. Giữ `drillId,startedAt,finishedAt,durationMs,backupFile,steps,failureReason?` và bổ sung các trường bên dưới. |
| `POST` | `/api/admin/backups/restore` | Dùng `{backupId,targetTime,target:"recovery",confirmed:true}` với thời gian ISO 8601 kèm offset. Bỏ `target` mặc định dùng recovery. Sai đích, thiếu xác nhận hay thiếu múi giờ trả 400. Khi được nhận, trả 202 với `jobId` và `status`. |
| `POST` | `/api/admin/backups/compare` | Body `{schema,tables?}`. Trả `200` với `{schema,comparedAt,tables,complete,requestedTableCount,comparedTableCount,unprocessedTables,reason,missingIn,consistency}` và `Cache-Control: no-store`. |

Các route này yêu cầu role `ADMIN`. Thiếu xác thực trả 401, tài khoản CUSTOMER trả 403. `after` không phải số hoặc âm trả 400 `VALIDATION_FAILED`. Tác vụ đang bận hoặc đích được giữ điều tra khi yêu cầu Drill hay Restore trả 409 `CONFLICT`. Compare với schema ngoài danh sách như `mysql` trả 404. Xem [kiểm thử qua Gateway](./BACKUP_HANDOVER.md#gateway-admin-và-mysql).

`GET /api/admin/backups/status` trả thêm `r2Warnings`, mảng mã cảnh báo cấu hình. `R2_IMAGE_BUCKET_CONFLICT` chặn ghi khi trùng kho ảnh. `R2_RESTORE_KEY_NOT_SEPARATE` báo khóa đọc thiếu hoặc trùng với khóa ghi. Mảng rỗng không xác nhận quyền thực tế trên R2. Các trường lỗi vận hành chỉ trả mã hoặc thông báo đã giới hạn, không kèm chẩn đoán thô của MySQL hay R2.

Tác vụ `prepare_binlogs` giữ khóa và ghi audit. Sau `SUCCEEDED`, đọc lại status và danh sách binlog. `restore_recovery` chỉ dùng chuỗi đã lưu và xác minh trước khi thay recovery. Kết quả thành công có thêm `lastRestore.lastCommitUtc`.

HTTP `202` chỉ xác nhận đã tiếp nhận. Theo dõi đúng mã cả khi chuyển tab. Nếu mã thay đổi trước khi đọc được kết quả, giữ trạng thái chưa xác nhận cho mã cũ. `operationDurationMs` tính đến hiện tại khi `RUNNING`, dừng tại `operationCompletedAt` khi `SUCCEEDED` hoặc `FAILED`. Kiểm tra thêm `lastFullBackupError`, `lastBinlogArchiveError`, `lastRestoreError` và kết quả diễn tập. Tác vụ bị ngắt do khởi động lại được đánh dấu `FAILED`.

`workerStartedAt` là thời điểm khởi động. `stateAvailable` cho biết có trạng thái đã lưu và `scanConfirmed` cho biết tiến trình hiện tại đã ghi mốc quét thành công. Các trường bổ sung gồm `fullBackupAgeSeconds`, `fullBackupOverdue`, `tempFreeBytes`, `lastBackupErrorAt` và `lastSuccessfulDrillAt`. Mốc diễn tập chỉ tính kết quả `PASS` đã nạp và kiểm chứng nội dung theo snapshot. Trường chưa có dữ liệu có thể vắng hoặc bằng `null`. Xem [chỉ số vận hành](./BACKUP_RECOVERY.md#giám-sát-và-cảnh-báo-giai-đoạn-6).

Status trả `lastBinlogScanAttemptAt`, `lastBinlogScanAt`, `lastBinlogRotationAt`, `lastBinlogUploadAt`, `lastVerifiedCommitAt` và `oldestUnarchivedCommitAt` theo UTC nếu có. `binlogScanAgeSeconds` tính từ lần quét thành công. `unarchivedAgeSeconds` chỉ có giá trị khi `binlogHealth=PENDING`. Các trạng thái còn lại gồm `IDLE`, `STALE`, `GAP`, `ERROR` và `UNKNOWN`. Kiểm tra riêng `missingBinlogs` kể cả khi `lastBinlogArchiveError` trống. Xem [cách đọc các mốc](./BACKUP_RECOVERY.md#theo-dõi-giao-dịch-chưa-lưu-và-chuẩn-bị-binlog-giai-đoạn-5).

**Diễn tập Restore.** Yêu cầu xác nhận cho phép thay dữ liệu của sáu schema trên recovery dùng chung. Khi đang điều tra, có tác vụ khác hoặc không giữ được khóa trên đúng đích, trả `409`. Nếu không chọn bản sao, worker lấy bản mới nhất khi bắt đầu xử lý.

- `jobId` dùng để theo dõi yêu cầu đã nhận. Chỉ lấy kết quả khớp mã này. `drillId` là mã riêng của kết quả đã kết thúc. Các bản ghi cũ có thể thiếu `jobId`.
- `scope=FULL_RESTORE`, `status` và `FULL_RESTORE` có cùng kết luận khi kết thúc. `PASS` yêu cầu nội dung khớp bằng chứng cùng snapshot. `PARTIAL` báo thiếu bằng chứng. `FAIL` báo lỗi nạp hoặc kiểm chứng. `PITR_REPLAY=NOT_RUN` cho lượt Admin hiện tại. Xem [diễn tập độc lập](./RECOVERY_DRILL.md) để kiểm thử PITR.
- `imported` cho biết đã nạp xong. `verificationLevel` lần lượt có thể là `NONE`, `IMPORTED`, `INVENTORY_ONLY`, `SNAPSHOT_CONTENT` hoặc `LEGACY_UNVERIFIED` cho kết quả cũ. Các trường `verifiedTables`, `failedStep` và `mismatch` xuất hiện khi có thông tin. Phiên bị ngắt có thể chưa biết đã nạp xong hay chưa.

Compare dùng hợp các bảng ở hai nguồn khi bỏ trống `tables`. Nếu chỉ định, tên trùng được đối chiếu một lần. Vượt 100 phần tử đầu vào hoặc 100 bảng khi tự dò, hay tên không hợp lệ trả `400`. Schema ngoài danh sách cho phép trả `404`. Mất kết nối lúc lập danh mục hoặc hai nguồn cùng UUID trả `503`. Thiếu schema hợp lệ trả `200` với `reason=SCHEMA_MISSING`, `complete=false` và `missingIn` bằng `PRIMARY`, `RECOVERY` hoặc `BOTH`.

- `requestedTableCount` là số bảng trong phạm vi, có thể là `null` nếu hết giờ khi tự dò. `comparedTableCount` đếm các bảng `SAME` và `DIFFERENT`. `unprocessedTables` liệt kê tên các bảng còn lại đã biết. Khi `complete=false`, xem `reason` gồm `SCHEMA_MISSING`, `NO_TABLES`, `TIMEOUT`, `SOURCE_CHANGED`, `UNVERIFIED` hoặc `INCOMPLETE`.
- Mỗi bảng có `name`, `status`, `primaryRows`, `recoveryRows`, `checksumEqual`, `missingInPrimary`, `addedInPrimary`, `changed`, `truncated`. Số dòng và `checksumEqual` có thể là `null` nếu chưa xác minh. `checksumEqual` giữ tên cũ và nay phản ánh kết quả so sánh đầy đủ từng giá trị. Bảng đã đối chiếu có tổng `missingCount`, `addedCount`, `changedCount`. Mỗi danh sách xem trước tối đa 50 phần tử.
- `MISSING_TABLE` có `missingIn` như trên. `STRUCTURE_DIFFERENT` báo cấu trúc khác. `SKIPPED` có `reason` và `skippedReason`. Không suy ra bảng rỗng từ danh sách xem trước trống.
- `consistency` có các giá trị `FROZEN`, `OBSERVED_STABLE`, `SOURCE_CHANGED`, `UNVERIFIED`. Xem [điều kiện và giới hạn Compare](./BACKUP_RECOVERY.md#so-sánh-dữ-liệu) trước khi kết luận.

API lỗi dùng RFC 7807: phản hồi giữ `status` và `detail`, có `code`, và có `errors` kiểu map field → message khi validation thất bại. Các mã gồm `VALIDATION_FAILED`, `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`, `METHOD_NOT_ALLOWED`, `UNSUPPORTED_MEDIA_TYPE`, `NOT_ACCEPTABLE`, `PAYLOAD_TOO_LARGE`, `CONFLICT`, `DUPLICATE_IDENTITY`, `RATE_LIMITED`, `UPSTREAM_UNAVAILABLE`, `INTERNAL_ERROR`, `BOOKING_SLOT_TAKEN`, `BOOKING_QUOTA_EXCEEDED`, `INVALID_STATE`, `ACCOUNT_LOCKED`, `EMAIL_NOT_VERIFIED` nếu mã có tình huống code thật sự.

There is no Marketplace or Payment service/API in the current backend. Payment lifecycle and saga are deferred; `/api/payments/**` is not a supported contract.

## Internal service calls

Internal HTTP endpoints are server-to-server only, require the relevant `X-Service-Api-Key`, and are not routed through Gateway.

| Caller → owner | Purpose |
|---|---|
| Booking → Catalog/Profile | Validate package/category and provider eligibility before creating a booking. |
| Review → Booking | Verify completed-booking reviewer/target eligibility. |
| Profile → Identity/Catalog | Check account status and category state. |
| Profile → Review | Page through `GET /internal/reviews/provider-visibility` for provider rating reconciliation. |
| Catalog → Profile | Check provider eligibility for a category. |
| Notification → Identity | Read recipient email only when optional SMTP delivery is enabled. |

Catalog, Profile, Booking and Review publish through transactional outboxes. Notification consumes package, provider decision and booking events. Profile consumes `ReviewSubmitted` and `ReviewVisibilityChanged`. Catalog consumes provider suspension changes from Profile. See [event flows](./architecture/communication-flow.md).

## Contract conventions

- Protected API: `Authorization: Bearer <accessToken>`; JWT uses RS256, issuer and audience. Admin routes require role `ADMIN`; service owner remains authoritative for ownership.
- JSON requests use `Content-Type: application/json`. Internal API keys and tokens must not be sent to browser code.
- Domain-service exception handlers use Spring `ProblemDetail` enriched with `code` (UPPER_SNAKE_CASE error code) and optional `errors` map for validation. Treat HTTP status and `code` as authoritative.
- Pagination is endpoint-specific: `page` is zero-based; endpoints may use `size` or `limit`. Shared pagination handling normalizes negative pages to `0` and sizes to `1–100`; provider browse is additionally capped at 12. Catalog package queries reject invalid page/size values with HTTP 400. Consult the OpenAPI/service README for each route.
- Public errors, state transitions and optional fields are defined by the owning service. Route presence alone is not evidence that an unimplemented workflow is supported.

See the [API Integration Guide](./API_INTEGRATION_GUIDE.md) for client setup and examples, and the [service README files](./services) for owner-specific routes and rules.
