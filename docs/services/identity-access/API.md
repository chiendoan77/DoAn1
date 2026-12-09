# Identity & Access API

Public API đi qua Gateway. Token được frontend gửi tới BFF; password hash không được trả về client.

| Method | Path | Quyền | Hợp đồng hiện tại |
|---|---|---|---|
| POST | `/api/auth/register` | Public | `{email, phoneNumber, username, fullName, password, role}`; role chỉ `CUSTOMER` hoặc `PROVIDER`. Tạo tài khoản chưa xác thực và gửi mã 8 chữ số qua SMTP. |
| POST | `/api/auth/email-verification/verify` | Public | `{email, code}`; xác thực mã dùng một lần, có hạn 10 phút và tối đa 5 lần nhập sai. |
| POST | `/api/auth/email-verification/resend` | Public | `{email}`; gửi lại mã nếu tài khoản cần xác thực và đã qua cooldown 60 giây. Trả thông báo chung để không tiết lộ tài khoản. |
| POST | `/api/auth/login` | Public | `{identifier, password}`; identifier là email hoặc số điện thoại. Chỉ tài khoản ACTIVE đã xác thực email mới đăng nhập được; trả access token, refresh token, TTL và account DTO. |
| POST | `/api/auth/forgot-password` | Public | `{identifier}`; trả phản hồi chung và chỉ gửi token một lần qua email khi `PASSWORD_RESET_EMAIL_ENABLED=true`; lưu SHA-256 hash, hết hạn sau 1 giờ. Không trả token trong JSON. |
| POST | `/api/auth/reset-password` | Public | `{token, newPassword}`; xác thực mã hash chưa dùng và còn hạn; cập nhật mật khẩu mới và thu hồi toàn bộ phiên đăng nhập cũ. |
| POST | `/api/auth/refresh` | Public | `{refreshToken}`; rotate refresh token và phát cặp token mới. |
| POST | `/api/auth/logout` | Public | `{refreshToken}`; thu hồi refresh-token family. Với refresh token hợp lệ của tài khoản `ADMIN`, Identity thu hồi mọi refresh session của tài khoản đó; tài khoản vẫn tồn tại. |
| GET | `/api/me` | Authenticated | Trả account DTO hiện tại. |
| GET | `/api/admin/users?page=0&size=20` | ADMIN | Trang tài khoản với trạng thái và ngày tạo; không trả password hash hay refresh tokens; `size` tối đa 100. |
| PATCH | `/api/admin/users/{accountId}/status` | ADMIN | Body `{ "status": "ACTIVE|SUSPENDED", "reason": "..." }`; ghi audit khi status đổi. |
| GET | `/internal/accounts/{accountId}/status` | `PROFILE_IDENTITY_API_KEY` | Trả account status; endpoint không qua Gateway. |
| GET | `/internal/accounts/{accountId}/email` | `NOTIFICATION_IDENTITY_API_KEY` | Chỉ trả `{ "email": "..." }` cho Notification service; endpoint không qua Gateway. |

Tài khoản mới phải xác thực email trước khi login. Mã chỉ được lưu dạng BCrypt hash; mã xác thực hết hạn sau 10 phút, tối đa 5 lần nhập sai và cooldown gửi lại là 60 giây. Email xác thực dùng SMTP Identity đã cấu hình cho password reset. Tài khoản hiện hữu được giữ trạng thái đã xác thực qua migration mặc định. Login cũng từ chối account không ACTIVE. JWT dùng RS256 với `JWT_PRIVATE_KEY_BASE64` ở Identity và `JWT_PUBLIC_KEY_BASE64` ở Gateway/services; token có issuer/audience, access TTL mặc định 900 giây và refresh TTL mặc định 30 ngày. Logout xóa Admin không lập tức vô hiệu access JWT đã phát; token này vẫn có thể được service xác minh chữ ký đến khi hết TTL. Profile và Notification dùng hai service API key riêng cho các endpoint nội bộ; không expose các key này ra frontend.

Bootstrap Admin tùy chọn bằng `BOOTSTRAP_ADMIN_ENABLED` và các biến `BOOTSTRAP_ADMIN_*`. Admin logout thu hồi mọi refresh session của tài khoản đó nhưng không xóa account. Phone verification chưa triển khai. Password reset cần cấu hình SMTP Identity và `PUBLIC_APP_URL` trước khi bật.
