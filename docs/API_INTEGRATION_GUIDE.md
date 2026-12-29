# Hướng dẫn tích hợp API từ bên ngoài

Tài liệu này dành cho web/mobile clients, Postman và hệ thống server bên ngoài. Chỉ gọi API qua API Gateway; không gọi service port, database hoặc `/internal/**` từ client.

## 1. Địa chỉ kết nối

| Môi trường | Base URL | Ghi chú |
|---|---|---|
| Docker Compose, gọi từ máy host | `http://localhost:8080` | Gateway được bind vào loopback trong Compose. |
| Container cùng Docker network | `http://api-gateway:8080` | Dùng tên service Compose; không dùng `localhost` bên trong container. |
| Môi trường triển khai | `https://<api-domain>` | Domain/TLS/reverse proxy phải được cấu hình để forward tới Gateway; repository chưa định nghĩa domain production. |

Ghép base URL với path API, ví dụ `http://localhost:8080/api/catalog/packages`. Mọi service port khác là chi tiết triển khai, không phải public API. Gateway nội bộ không được expose trực tiếp ra Internet; môi trường public cần TLS, firewall/reverse proxy và secret configuration riêng.

## 2. Headers và định dạng

- JSON request: `Content-Type: application/json`.
- Protected endpoint: `Authorization: Bearer <accessToken>`.
- Query/path ID dạng UUID trừ `categoryId` là mã string (ví dụ `cleaning`, `repair`).
- Thời gian booking là ISO-8601 có UTC offset, ví dụ `2030-01-15T09:00:00+07:00`; thời điểm gửi phải ở tương lai.
- Giá dịch vụ là số nguyên VND, không gửi phần thập phân.
- Admin endpoint cần access token có role `ADMIN`; chỉ backend Identity được cấu hình bootstrap Admin. Không cho phép client tự cấp role.

## 3. Đăng ký, đăng nhập và phiên

Đăng ký user public chỉ chấp nhận role `CUSTOMER` hoặc `PROVIDER`. Admin được khởi tạo riêng bằng cấu hình server-side; không đăng ký Admin qua API.
Sau `POST /api/auth/register`, Identity gửi mã xác thực 8 chữ số qua SMTP. Gọi `POST /api/auth/email-verification/verify` với `{ email, code }` trước khi đăng nhập; nếu cần gửi lại, gọi `POST /api/auth/email-verification/resend` với `{ email }`. Mã hết hạn sau 10 phút, tối đa 5 lần nhập sai, và resend có cooldown 60 giây. Tài khoản hiện hữu được giữ trạng thái đã xác thực.

PowerShell example:

```powershell
$baseUrl = "http://localhost:8080"
$login = Invoke-RestMethod `
  -Method Post `
  -Uri "$baseUrl/api/auth/login" `
  -ContentType "application/json" `
  -Body (@{ identifier = "customer@example.test"; password = "replace-with-local-password" } | ConvertTo-Json)

$accessToken = $login.accessToken
$headers = @{ Authorization = "Bearer $accessToken" }
Invoke-RestMethod -Method Get -Uri "$baseUrl/api/me" -Headers $headers
```

`identifier` có thể là email hoặc số điện thoại. Response login trả `accessToken`, `refreshToken`, thời hạn và account DTO. Access token dùng với protected API; refresh token chỉ dùng với Identity refresh/logout, lưu kín và không ghi log.

Refresh rotation:

```powershell
$refreshed = Invoke-RestMethod `
  -Method Post `
  -Uri "$baseUrl/api/auth/refresh" `
  -ContentType "application/json" `
  -Body (@{ refreshToken = $login.refreshToken } | ConvertTo-Json)
$accessToken = $refreshed.accessToken
```

Logout:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri "$baseUrl/api/auth/logout" `
  -ContentType "application/json" `
  -Body (@{ refreshToken = $refreshed.refreshToken } | ConvertTo-Json)
```

Không dùng lại refresh token sau khi làm mới. Đăng xuất bằng token hợp lệ thu hồi nhóm refresh token của khách hoặc nhà cung cấp. Với Admin, Identity thu hồi toàn bộ phiên làm mới của tài khoản và giữ tài khoản. Access JWT đã phát vẫn có hiệu lực tới hết TTL. Trình duyệt dùng cookie HttpOnly qua BFF. Client bên ngoài gọi Gateway bằng Bearer token.

## 4. Ví dụ gọi API nghiệp vụ

### Duyệt gói đã được duyệt

```powershell
Invoke-RestMethod -Method Get -Uri "$baseUrl/api/catalog/packages?categoryId=cleaning&page=0&size=20"
```

### Lưu hồ sơ khách hàng

```powershell
$customerProfile = @{
  displayName = "Khách hàng mẫu"
  phoneNumber = "+84901234567"
  defaultAddress = "Quận 1, TP. Hồ Chí Minh"
} | ConvertTo-Json

Invoke-RestMethod -Method Put `
  -Uri "$baseUrl/api/customer/profile" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $customerProfile
```

### Tạo booking từ package

Lấy `id` từ một package APPROVED và thay UUID ví dụ bên dưới bằng ID đó.

```powershell
$booking = @{
  packageId = "00000000-0000-0000-0000-000000000000"
  scheduledAt = "2030-01-15T09:00:00+07:00"
  address = "Quận 1, TP. Hồ Chí Minh"
  description = "Mô tả công việc cần thực hiện"
} | ConvertTo-Json

Invoke-RestMethod -Method Post `
  -Uri "$baseUrl/api/bookings" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body $booking
```

Booking đồng bộ xác thực package/provider qua Catalog/Profile và lưu snapshot tên, giá, thời lượng. Booking mở thứ hai cùng customer/category chờ Admin review; lần ba bị chặn. Customer/provider/Admin có API hủy khi booking đang mở; reschedule và thanh toán chưa có.

## 5. Routes và OpenAPI

Danh sách route theo service, quyền truy cập và URL OpenAPI hiện hành nằm trong [API reference](./API_DOCUMENTATION.md). Dùng OpenAPI của service owner trong profile `dev` để kiểm tra method, parameters, request/response schema; Swagger UI không phải production endpoint. Các chi tiết quy tắc nghiệp vụ nằm trong README của service tương ứng.

## 6. Versioning và lỗi

- API hiện tại chưa có path version như `/v1`; thay đổi contract cần được ghi trong service API docs và thông báo cho consumer.
- Package update/moderation dùng `expectedVersion` hoặc `If-Match` theo endpoint; version cũ bị từ chối để tránh ghi đè thay đổi mới.
- Service exception handlers thường trả Spring `ProblemDetail`; status và phần mở rộng validation tùy endpoint. Dùng HTTP status làm căn cứ, đọc `detail` nếu có và tham khảo OpenAPI của service owner thay vì giả định một status chung.
- Không retry các POST tạo nghiệp vụ một cách mù quáng: API hiện không cung cấp idempotency key dùng chung; kiểm tra semantics của endpoint trước khi retry.

## 7. Browser, BFF và CORS

Frontend trong repo dùng BFF tại `/api/backend/{path}` để thêm Bearer token từ HttpOnly cookie và forward request tới Gateway. BFF session endpoints xử lý login/refresh/logout; browser không đọc token trực tiếp. API Gateway không cấu hình CORS trong application. Các API được gọi trực tiếp từ trình duyệt cần cấu hình CORS tại reverse proxy hoặc tầng triển khai phù hợp.

## 8. Giao tiếp nội bộ (không phải public integration)

| Caller → owner | Internal operation | Mục đích |
|---|---|---|
| Booking → Catalog | Đọc package/category | Xác minh dữ liệu để tạo booking |
| Booking → Profile | Kiểm tra provider eligibility | Xác minh provider trước khi tạo booking |
| Review → Booking | Kiểm tra review eligibility | Xác minh completion, reviewer và review target |
| Profile → Identity/Catalog | Kiểm tra account/category | Từ chối account hoặc category không hợp lệ |
| Notification → Identity | Đọc email account | Chỉ dùng khi outbound SMTP được bật |
| Catalog → Profile | Kiểm tra điều kiện cung cấp dịch vụ | Xác nhận nhà cung cấp theo danh mục |
| Profile → Review | `GET /internal/reviews/provider-visibility` | Đối soát điểm khi Admin yêu cầu |
| Profile ← Review | RabbitMQ `ReviewSubmittedEvent`, `ReviewVisibilityChangedEvent` | Cập nhật điểm khi tạo, sửa, ẩn hoặc hiện đánh giá |
| Catalog ← Profile | RabbitMQ `ProviderSuspensionChangedEvent` | Ẩn hoặc hiện lại gói khi trạng thái đình chỉ thay đổi |
| Notification ← Catalog/Profile/Booking | RabbitMQ lifecycle events | Tạo inbox notification |

HTTP nội bộ dùng `X-Service-Api-Key`. Không gửi khóa dịch vụ, thông tin broker hoặc khóa ký JWT cho trình duyệt. Các bên nhận sự kiện xử lý được bản tin giao lặp. Xem [sơ đồ giao tiếp](./architecture/communication-flow.md).

## 9. Lưu ý triển khai

- RS256 keys, database/broker credentials và service API keys phải được cấu hình riêng theo môi trường; không dùng giá trị local mặc định cho production.
- Production API cần HTTPS và kiểm soát nguồn truy cập ở reverse proxy/firewall.
- Không public port MySQL/RabbitMQ hoặc port microservice. Chỉ công bố một API domain qua reverse proxy tới Gateway.
- Metrics/tracing được cấu hình trong Compose; runtime production, rate limiting toàn cục (Gateway chỉ giới hạn `/api/auth/**`), central log collection và mTLS chưa được xác minh/triển khai hoàn chỉnh.
