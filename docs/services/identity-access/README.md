# Identity & Access

## Vai trò và ranh giới

Identity sở hữu tài khoản, credential, role, trạng thái ACTIVE/SUSPENDED và audit thay đổi trạng thái. Admin là role, không phải service riêng. Service khác dùng JWT claims hoặc API nội bộ để kiểm tra account status; không truy vấn schema Identity.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `POST /api/auth/register`, `/api/auth/email-verification/verify`, `/resend` | Public | Tạo account CUSTOMER/PROVIDER và xác minh email. |
| `POST /api/auth/login`, `/refresh`, `/logout` | Public | Đăng nhập và quản lý refresh-token family. |
| `POST /api/auth/forgot-password`, `/reset-password` | Public | Password reset một lần; gửi email chỉ khi được bật cấu hình. |
| `GET /api/me` | Authenticated | Account hiện tại. |
| `GET /api/admin/users`, `PATCH /api/admin/users/{accountId}/status` | ADMIN | Liệt kê account và đổi trạng thái có lý do/audit. |
| `GET /internal/accounts/{accountId}/status` | Profile API key | Account status nội bộ, không qua Gateway. |
| `GET /internal/accounts/{accountId}/email` | Notification API key | Email phục vụ delivery tùy chọn, không qua Gateway. |

Contract chi tiết và OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Identity sở hữu schema `doan1_identity`, quản lý bằng Flyway; Hibernate dùng `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `accounts` | Credential hash, email/phone/username, role, status và metadata xác minh/lockout. |
| `account_status_history` | Audit thay đổi status và lý do. |
| `refresh_tokens` | SHA-256 token hash, family, expiry/revocation; không lưu raw token. |
| `password_reset_tokens` | SHA-256 reset-token hash, expiry và trạng thái sử dụng. |

Không có foreign key tới service khác; account IDs được các service lưu làm tham chiếu.

## Sự kiện

Identity không phát hoặc tiêu thụ domain event.

## Quy tắc nghiệp vụ riêng

- Đăng ký công khai chỉ nhận role `CUSTOMER` hoặc `PROVIDER`; không thể tự đăng ký ADMIN.
- Account mới cần mã email 8 chữ số trước khi đăng nhập; mã một lần, hết hạn 10 phút, tối đa 5 lần sai và cooldown gửi lại 60 giây. Account cũ được giữ trạng thái đã xác minh.
- Mật khẩu lưu BCrypt. Refresh token lưu hash và rotate theo family. Khi phát hiện dùng lại token, Identity thu hồi cả family. Đăng xuất với token hợp lệ thu hồi family hiện tại của khách hoặc nhà cung cấp. Với Admin, Identity thu hồi mọi phiên làm mới và giữ tài khoản theo DEC-020. Access JWT vẫn có hiệu lực đến khi hết hạn.
- Password reset dùng token một lần, hết hạn sau 1 giờ; không gửi password qua email. Phone verification chưa triển khai.
- Login từ chối account không ACTIVE; status change ADMIN có audit và yêu cầu lý do.

## Cấu hình

Identity giữ `JWT_PRIVATE_KEY_BASE64`; service khác chỉ nhận public key. JWT issuer/audience/TTL, MySQL credentials, tùy chọn SMTP, `PASSWORD_RESET_EMAIL_ENABLED` và Bootstrap Admin lấy từ environment; mẫu nằm trong `.env.example`. Không dùng key local cho production.
