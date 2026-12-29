# API Gateway

## Vai trò và ranh giới

Gateway là entry point HTTP cho client; định tuyến request nhưng không sở hữu nghiệp vụ hoặc dữ liệu domain. Gateway xác minh JWT RS256 trên route cần đăng nhập. Service sở hữu workflow tiếp tục kiểm tra role và quyền sở hữu tài nguyên. `/internal/**` và các cổng service không được route ra public.

## API chính

| Prefix | Service sở hữu | Quyền / mục đích |
|---|---|---|
| `/api/auth/**`, `/api/me/**`, `/api/admin/users/**` | Identity | Đăng ký, xác thực, phiên đăng nhập và quản trị tài khoản. |
| `/api/services/*/providers/**`, `/api/services/providers/**`, `/api/provider/profile/**`, `/api/provider/applications/**`, `/api/admin/providers/**`, `/api/customer/profile/**` | Profile | Tra cứu và quản lý hồ sơ provider/customer. |
| `/api/catalog/**`, `/api/services/categories`, `/api/provider/packages/**`, `/api/admin/categories/**`, `/api/admin/packages/**` | Catalog | Danh mục và gói dịch vụ. |
| `/api/bookings/**`, `/api/provider/bookings/**`, `/api/admin/bookings/**` | Booking | Đặt lịch và thao tác theo vai trò. |
| `/api/reviews/**`, `/api/admin/reviews/**` | Review | Tạo, xem và kiểm duyệt review. |
| `/api/notifications/**` | Notification | Inbox của account đã đăng nhập. |
| `/api/admin/backups/**` | Backup | Thao tác backup/recovery dành cho ADMIN. |

Contract chi tiết và liên kết OpenAPI ở [API_DOCUMENTATION](../../API_DOCUMENTATION.md). OpenAPI/Swagger UI của service được bật trong profile `dev`; không dùng chúng làm public entry point.

## Dữ liệu

Gateway không có business database, repository domain hoặc schema riêng.

## Sự kiện

Gateway không phát hoặc tiêu thụ RabbitMQ event.

## Quy tắc nghiệp vụ riêng

- Xác minh chữ ký JWT RS256, issuer và audience ở edge, đồng thời chặn role thô theo prefix: `/api/admin/**` cần ADMIN, `/api/provider/**` cần PROVIDER, `/api/customer/**` cần CUSTOMER (sai role trả 403). Việc này không thay thế authorization trong service sở hữu dữ liệu.
- `JwtGatewayFilter` bảo vệ `/api/me`, `/api/provider/`, `/api/admin/`, `/api/customer/`, `/api/bookings`, `/api/reviews` và `/api/notifications`. Ngoại lệ đọc công khai là `GET /api/reviews/target/{targetId}`. `/api/reviews/mine` và các thao tác ghi vẫn cần JWT. Bộ lọc cũng bỏ qua `OPTIONS`.
- `AuthRateLimitFilter`: tối đa 10 request/60 giây theo IP + path cho `/api/auth/**`, vượt ngưỡng trả 429 kèm `Retry-After` (lưu trong bộ nhớ từng instance).
- `SecurityHeadersFilter` thêm security headers cho response.
- Không expose `/internal/**`, management endpoints hoặc internal service ports qua Gateway.
- Gateway forward request/response, không tự thay đổi domain contract.

## Cấu hình

Upstream URL và JWT public key được cấu hình qua environment của Compose; xem `.env.example` và [Deployment Guide](../../DEPLOYMENT_GUIDE.md). Gateway không cần database credential.
