# API Gateway

## Vai trò và ranh giới

Gateway là entry point HTTP cho client; định tuyến request nhưng không sở hữu nghiệp vụ hoặc dữ liệu domain. Gateway xác minh JWT RS256 trên route cần đăng nhập. Service sở hữu workflow tiếp tục kiểm tra role và quyền sở hữu tài nguyên. `/internal/**` và các cổng service không được route ra public.

## API chính

| Prefix | Service sở hữu | Quyền / mục đích |
|---|---|---|
| `/api/auth/**`, `/api/me/**`, `/api/admin/users/**` | Identity | Đăng ký, xác thực, phiên đăng nhập và quản trị tài khoản. |
| `/api/services/**/providers/**`, `/api/provider/profile/**`, `/api/provider/applications/**`, `/api/admin/providers/**`, `/api/customer/profile/**` | Profile | Tra cứu và quản lý hồ sơ provider/customer. |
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
- Các prefix bắt buộc JWT là danh sách cố định trong `JwtGatewayFilter`: `/api/me`, `/api/provider/`, `/api/admin/`, `/api/customer/`, `/api/bookings`, `/api/reviews`, `/api/notifications`. Route còn lại (auth, catalog, tra cứu provider) đi qua không cần JWT.
- `AuthRateLimitFilter`: tối đa 10 request/60 giây theo IP + path cho `/api/auth/**`, vượt ngưỡng trả 429 kèm `Retry-After` (lưu trong bộ nhớ từng instance).
- `SecurityHeadersFilter` thêm security headers cho response.
- Không expose `/internal/**`, management endpoints hoặc internal service ports qua Gateway.
- Gateway forward request/response, không tự thay đổi domain contract.

## WebSocket Admin Backup

Route `backup` xử lý cả REST và WebSocket. Với `GET /api/admin/backups/ws` có `Upgrade: websocket`, Gateway ưu tiên `Authorization`. Khi thiếu header, Gateway chỉ đọc cookie HttpOnly `nhatot_session` nếu có `Origin`. Gateway xác minh JWT và quyền ADMIN, chuyển tiếp Bearer và bỏ cookie. Backup kiểm tra quyền lần nữa và kiểm tra origin của trình duyệt. Endpoint từ chối query string và đóng phiên khi access token hết hạn.

- Kết nối thành công nhận `snapshot` với `status`, `entries` và `lastSeq`. Frame `status` mang trạng thái mới theo định dạng REST, frame `log` mang `entry` gồm `seq`, `timestamp`, `level`, `source`, `message`. Worker gửi `heartbeat` mỗi 25 giây.
- Khi thiếu dòng, gửi `{"type":"resume","lastSeq":42}`. Phản hồi `resume` gồm `entries` sau mốc đó và `lastSeq`. Nếu mốc đã bị loại hoặc vượt quá bộ đệm hiện tại, `reset` yêu cầu kết nối lại để lấy snapshot.
- [Hướng dẫn vận hành](../../BACKUP_RECOVERY.md#khung-nhật-ký) mô tả cấu hình origin và cách làm mới khi mất kết nối.

## Cấu hình

Upstream URL và JWT public key được cấu hình qua environment của Compose; xem `.env.example` và [Deployment Guide](../../DEPLOYMENT_GUIDE.md). Gateway không cần database credential.
