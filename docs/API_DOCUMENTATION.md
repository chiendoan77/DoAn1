# API reference

## Quy ước

- Public API entry point là API Gateway. Local base URL: `http://localhost:8080`; mọi path dưới đây được nối sau base URL.
- Browser app gọi Next.js BFF; client/service bên ngoài gọi Gateway, không gọi trực tiếp microservice.
- JSON request dùng `Content-Type: application/json`. API cần đăng nhập dùng `Authorization: Bearer <accessToken>`; service xác minh role và quyền sở hữu.
- Path `/internal/**` là server-to-server only, không được expose qua Gateway. Payment lifecycle/API chưa được triển khai và không có route qua Gateway.
- API hiện chưa có version prefix `/v1`. Thay đổi contract phải được cập nhật ở API docs của service sở hữu.

## OpenAPI (dev)

Mỗi service sinh `/v3/api-docs` và Swagger UI tại `/swagger-ui/index.html` khi chạy với profile `dev`. Cả hai endpoint bị tắt mặc định, bao gồm production; chỉ bật profile này trong môi trường phát triển local. API Gateway vẫn là entry point cho ứng dụng, còn các URL dưới đây là cổng loopback trực tiếp tới service để xem tài liệu.

| Service | Cổng local | OpenAPI JSON | Swagger UI |
|---|---:|---|---|
| Identity | 8081 | `http://localhost:8081/v3/api-docs` | `http://localhost:8081/swagger-ui/index.html` |
| Profile | 8085 | `http://localhost:8085/v3/api-docs` | `http://localhost:8085/swagger-ui/index.html` |
| Catalog | 8086 | `http://localhost:8086/v3/api-docs` | `http://localhost:8086/swagger-ui/index.html` |
| Booking | 8083 | `http://localhost:8083/v3/api-docs` | `http://localhost:8083/swagger-ui/index.html` |
| Review | 8088 | `http://localhost:8088/v3/api-docs` | `http://localhost:8088/swagger-ui/index.html` |
| Notification | 8087 | `http://localhost:8087/v3/api-docs` | `http://localhost:8087/swagger-ui/index.html` |
| Backup | 8090 | `http://localhost:8090/v3/api-docs` | `http://localhost:8090/swagger-ui/index.html` |

## Identity & Access

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| POST | `/api/auth/register` | Public | `{email, phoneNumber, username, fullName, password, role}`; role `CUSTOMER` hoặc `PROVIDER`. |
| POST | `/api/auth/login` | Public | `{identifier, password}`; trả access/refresh tokens, TTL và account DTO. |
| POST | `/api/auth/forgot-password` | Public | `{identifier}`; gửi reset link qua SMTP khi được bật; response không chứa token. |
| POST | `/api/auth/reset-password` | Public | `{token, newPassword}`; token SHA-256 one-time, thu hồi refresh sessions khi thành công. |
| POST | `/api/auth/refresh` | Public | `{refreshToken}`; rotate refresh token. |
| POST | `/api/auth/logout` | Public | `{refreshToken}`; revoke refresh-token family. |
| GET | `/api/me` | Authenticated | Account hiện tại. |
| GET | `/api/admin/users?page=0&size=20` | ADMIN | Trang tài khoản gồm thông tin liên hệ, vai trò, trạng thái và ngày tạo; không trả credential; `size` tối đa 100. |
| PATCH | `/api/admin/users/{accountId}/status` | ADMIN | `{status: ACTIVE\|SUSPENDED, reason}`; audit khi đổi status. |

## Profile

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| GET | `/api/services/{categoryId}/providers?limit=10` | Public | Provider đã duyệt ở trang đầu (tương thích cũ); mặc định 10, limit tối đa 12. |
| GET | `/api/services/{categoryId}/providers/page?page=0&limit=10` | Public | Trang provider đã duyệt; response có `content`, `totalElements`, `totalPages`, `size`, `number`; mặc định 10, limit tối đa 12. |
| GET | `/api/services/providers/search?categoryId=...&q=...&minRating=...&sort=rating&page=0&limit=10` | Public | Tìm provider theo từ khóa/điểm/category; sort `rating`, `reviews` hoặc `name`, có phân trang. |
| GET | `/api/services/providers/{providerId}` | Public | Provider detail đã duyệt/không suspended. |
| GET | `/api/services/{categoryId}/providers/{providerId}` | Public | Provider theo category. |
| POST | `/api/provider/applications` | PROVIDER | Tạo hồ sơ với danh sách `categoryIds` không rỗng, không trùng; Catalog xác minh từng category active. |
| GET/PUT | `/api/provider/profile` | PROVIDER | Xem hồ sơ cùng mọi category/status/rejectionReason; cập nhật thông tin vẫn đưa profile về `PENDING` theo DEC-009. |
| POST | `/api/provider/profile/categories` | PROVIDER | `{categoryIds:[...]}` đăng ký thêm không giới hạn; category mới chờ Admin duyệt, không làm thay đổi profile/category đã duyệt. |
| DELETE | `/api/provider/profile/categories/{categoryId}` | PROVIDER | Rút yêu cầu category chỉ khi trạng thái `PENDING`. |
| GET/PUT | `/api/customer/profile` | CUSTOMER | Profile khách hàng; PUT nhận `{displayName, phoneNumber, defaultAddress}`. |
| GET | `/api/admin/providers/pending` | ADMIN | Danh sách hồ sơ chờ duyệt. |
| PATCH | `/api/admin/providers/{providerId}/approval` | ADMIN | Approve/reject provider application. |
| GET | `/api/admin/providers/category-requests?status=PENDING&page=0&size=20` | ADMIN | Queue phân trang, lọc trạng thái; mặc định `PENDING`. |
| PATCH | `/api/admin/providers/{providerId}/categories/{categoryId}/approval` | ADMIN | `{decision: APPROVE|REJECT, reason?}`; lý do bắt buộc khi từ chối, ghi audit và outbox. |
| PATCH | `/api/admin/providers/{providerId}/suspension` | ADMIN | `{suspended: boolean}`. |

## Catalog

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| GET | `/api/catalog/categories`, `/api/services/categories` | Public | Chỉ category active, sắp theo `displayOrder`; response có `id`, `name`, `description`, `icon`, `displayOrder`, `active`. |
| GET | `/api/catalog/categories/{id}` | Public | Chi tiết category. |
| GET | `/api/admin/categories` | ADMIN | Mọi category, gồm inactive. |
| POST | `/api/admin/categories` | ADMIN | Tạo category `{id,name,description,icon,displayOrder}`; `id` slug duy nhất 3–40 ký tự thường/số/gạch ngang. |
| PUT | `/api/admin/categories/{id}` | ADMIN | Sửa metadata, không đổi ID. |
| PATCH | `/api/admin/categories/{id}/active` | ADMIN | `{active,reason?}`; reason bắt buộc khi tắt và được lưu trong history/audit. |
| GET | `/api/admin/categories/{id}/history` | ADMIN | Lịch sử tạo/sửa/bật/tắt category. |
| GET | `/api/catalog/packages` | Public | Lọc bằng `categoryId`, `providerId`, `q`, `minPrice`, `maxPrice`, `page`, `size`, `sort`, `direction`; chỉ package APPROVED. |
| GET | `/api/catalog/packages/{id}` | Public | Package APPROVED. |
| POST | `/api/provider/packages` | PROVIDER | Tạo DRAFT package; giá VND nguyên số. |
| GET | `/api/provider/packages`, `/api/provider/packages/my` | PROVIDER | Danh sách package của mình. |
| GET/PUT/DELETE | `/api/provider/packages/{id}` | PROVIDER owner | Xem/sửa/archive; PUT cần `expectedVersion`; DELETE cần query `expectedVersion`. |
| POST | `/api/provider/packages/{id}/submit` | PROVIDER owner | `{expectedVersion}` để gửi duyệt. |
| GET | `/api/admin/packages` | ADMIN | Lọc package theo status/category/provider/query và paging. |
| GET | `/api/admin/packages/pending` | ADMIN | Queue chờ duyệt. |
| GET | `/api/admin/packages/{id}`, `/api/admin/packages/{id}/history` | ADMIN | Xem package và moderation history. |
| POST | `/api/admin/packages/{id}/approve`, `/api/admin/packages/{id}/deactivate` | ADMIN | `{expectedVersion}`. |
| POST | `/api/admin/packages/{id}/reject` | ADMIN | `If-Match: <version>` và `{reason}`. |

## Booking, Review và Notification

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| POST | `/api/bookings` | CUSTOMER | `{packageId, scheduledAt, address, description}`; package phải APPROVED. Response có package/price snapshots. |
| GET | `/api/bookings/mine` | Authenticated | Lịch sử của customer/provider hiện tại. |
| GET | `/api/admin/bookings?page=0&size=20&status=REQUESTED` | ADMIN | Tra cứu booking, phân trang và lọc trạng thái. |
| GET | `/api/admin/bookings/{bookingId}/review-context` | ADMIN | Xem booking pending cùng booking mở trước đó cùng customer/category. |
| PATCH | `/api/admin/bookings/{bookingId}/review` | ADMIN | `{decision: "APPROVE" | "REJECT"}`; approve chuyển sang `REQUESTED`, reject chuyển sang `REJECTED`. |
| PATCH | `/api/provider/bookings/{bookingId}/status` | PROVIDER được gán | `{status}`; trạng thái hợp lệ gồm `ACCEPTED`, `REJECTED`, `COMPLETED`. |
| POST | `/api/reviews` | Authenticated participant | `{bookingId, rating, comment?}`; Booking xác minh eligibility; rating 1–5. |
| GET | `/api/reviews/mine` | Authenticated | Review của account hiện tại. |
| GET | `/api/admin/reviews?page=0&size=20` | ADMIN | Danh sách review có phân trang, gồm trạng thái ẩn/hiện. |
| PATCH | `/api/admin/reviews/{reviewId}/moderation` | ADMIN | `{hidden, reason}`; ẩn/hiện review, lý do bắt buộc. |
| GET | `/api/notifications/mine` | Authenticated | Inbox in-app; field liên kết booking/package có thể null. |

Booking kiểm tra slot overlap; booking thứ hai cùng customer/category chờ Admin (`PENDING_ADMIN_REVIEW`) và giữ quota/slot, lần ba bị chặn. Admin xem booking mở trước đó rồi approve/reject; khách có thể hủy khi chờ. Slot timezone/boundaries và complaint workflow/context riêng còn mở. Reschedule và notification read/delete chưa triển khai.

## Database backup và recovery

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| POST | `/api/admin/backups` | ADMIN | Tạo và upload Full Backup gzip/SHA256 lên R2. |
| GET | `/api/admin/backups` | ADMIN | Danh sách full backup có metadata. |
| GET | `/api/admin/backups/status` | ADMIN | Trạng thái backup, archive và restore. |
| GET | `/api/admin/backups/binlogs` | ADMIN | Danh sách Binary Log đã archive. |
| POST | `/api/admin/backups/restore` | ADMIN | `{backupId,targetTime,target:"recovery",confirmed:true}`; trả `202` + `jobId`, chỉ restore vào recovery instance độc lập. |

Chi tiết PITR, R2, giới hạn và lệnh vận hành nằm trong [Backup và Recovery](./BACKUP_RECOVERY.md).

## Payment

Payment service chỉ có adapter-registry skeleton. Chưa có endpoint tạo/tra cứu transaction, webhook, refund hay event `PaymentSucceeded`; không gọi `/api/payments/**` như một contract đã hỗ trợ.

## Internal API và events

| Caller → service owner | Operation | Xác thực / mục đích |
|---|---|---|
| Booking → Catalog | `GET /internal/catalog/packages/{id}` | Service API key; chỉ trả package hợp lệ để tạo booking. |
| Booking → Profile | Provider eligibility lookup | Service API key; xác minh provider/category/account. |
| Review → Booking | `GET /internal/bookings/{bookingId}/review-eligibility?reviewerAccountId=...&reviewerRole=...` | `REVIEW_BOOKING_API_KEY` must be configured identically in Review and Booking; verifies completion, participant and target. |
| Profile → Identity | `GET /internal/accounts/{accountId}/status` | Service API key; xác minh account active. |
| Profile → Catalog | `GET /internal/categories/{id}` | `PROFILE_CATALOG_API_KEY`; xác minh category tồn tại và active, fail closed. |
| Catalog → Profile | `GET /internal/profiles/providers/{accountId}/eligibility?categoryId=...` | `CATALOG_PROFILE_API_KEY`; xác minh provider active/approved trong đúng category. |
| Marketplace → Profile/Review | Legacy export endpoints `/internal/migration/provider-profiles`, `/internal/migration/reviews` | Migration key; chỉ phục vụ import/đối soát legacy. |

`BookingCompleted`, `ReviewSubmitted`, package lifecycle và provider category decisions được ghi qua transactional outbox rồi phát RabbitMQ; category decisions tạo thông báo in-app idempotent. Đây là async integration, không phải HTTP endpoint public. Payment events/saga được hoãn.

## Tài liệu tích hợp

- [Hướng dẫn kết nối API bên ngoài](./API_INTEGRATION_GUIDE.md): base URL, đăng nhập/refresh/logout, PowerShell samples, browser/BFF, routing và internal network.
- [Gateway routes](./services/api-gateway/API.md)
- [Identity](./services/identity-access/API.md) · [Profile](./services/profile/API.md) · [Catalog](./services/catalog/API.md)
- [Booking](./services/booking/API.md) · [Review](./services/review/API.md) · [Notification](./services/notification/API.md)
- [Marketplace migration](./services/marketplace/API.md) · [Payment status](./services/payment/API.md)
