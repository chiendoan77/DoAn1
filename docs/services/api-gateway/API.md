# Gateway routes

API Gateway local chạy ở `http://localhost:8080`. Đây là public entry point cho client; môi trường public cần domain HTTPS/reverse proxy tới Gateway. Upstream service URLs cấu hình qua environment variables.

| Path | Service đích | Ghi chú |
|---|---|---|
| `/api/auth/**`, `/api/me/**`, `/api/admin/users/**` | Identity | Đăng ký/đăng nhập, session, user status. |
| `/api/services/*/providers/**`, `/api/services/providers/**`, `/api/provider/profile/**`, `/api/provider/applications/**`, `/api/admin/providers/**`, `/api/customer/profile/**` | Profile | `ProfileController`, `CustomerProfileController`; provider lookup, profile/category approval, Admin provider operations. |
| `/api/services/categories`, `/api/catalog/**` | Catalog | `ServiceCategoryAliasController`, `CatalogController`; public category/package browse. |
| `/api/provider/packages/**` | Catalog | `ProviderPackageController`; provider package CRUD and submission. |
| `/api/admin/packages/**`, `/api/admin/categories/**` | Catalog | `AdminPackageController`, `AdminCategoryController`; Admin package moderation and category CRUD. |
| `/api/reviews/**`, `/api/admin/reviews/**` | Review | `ReviewController`; customer/provider review operations and Admin moderation/listing. |
| `/api/bookings/**`, `/api/provider/bookings/**`, `/api/admin/bookings/**` | Booking | Booking và Admin tra cứu danh sách đã có; API Gateway yêu cầu JWT/role tương ứng. |
| `/api/notifications/**` | Notification | `NotificationController`; authenticated in-app inbox. |
| `/api/admin/backups/**` | Backup Service | Admin-only backup status, full backup creation, Binlog listing and restore on isolated recovery MySQL. |

Gateway xác minh JWT RS256, issuer `doan1-identity` và audience `doan1-platform` cho protected prefixes; endpoint public tiếp tục cho phép anonymous. Domain service vẫn kiểm tra role và ownership. Backup Service xác minh lại JWT và role ADMIN. Route tồn tại không xác nhận endpoint/business workflow tồn tại.

Không có route `/internal/**`; internal HTTP và RabbitMQ chỉ hoạt động trong backend network, xác thực bằng API key/credentials riêng. Không công bố port service ra Internet.

## CORS

API Gateway không cấu hình CORS trong application. Browser client gọi Gateway trực tiếp cần xử lý CORS ở reverse proxy hoặc tầng triển khai phù hợp.
