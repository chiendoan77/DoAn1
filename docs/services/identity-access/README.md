# Identity & Access

Identity sở hữu tài khoản, thông tin đăng nhập và role; đây không phải `admin-service`.

Đã triển khai đăng ký/đăng nhập, xác thực email 8 chữ số qua SMTP trước khi đăng nhập tài khoản mới, JWT RS256, refresh-token rotation/revocation, BCrypt password hash, unique email/phone/username, account ACTIVE/SUSPENDED, Admin status change/audit và bootstrap Admin tùy chọn. Mã xác thực dùng một lần, hết hạn sau 10 phút, tối đa 5 lần nhập sai và cooldown gửi lại 60 giây; account cũ được giữ xác thực. Đăng ký công khai chỉ chấp nhận `CUSTOMER` hoặc `PROVIDER`; tài khoản Admin không thể tự đăng ký. Profile kiểm tra account status qua internal API.

Identity giữ private signing key; các service khác chỉ nhận public key. Refresh token raw chỉ được trả khi đăng nhập/refresh, database lưu hash SHA-256 và family để rotate; replay thu hồi family. Logout thu hồi refresh token, nhưng access JWT còn hiệu lực đến TTL. Password reset gửi liên kết một lần, hết hạn sau 1 giờ; SMTP và luồng gửi mặc định tắt đến khi cấu hình `PASSWORD_RESET_EMAIL_ENABLED`. Không gửi mật khẩu rõ qua email. Xác minh số điện thoại chưa triển khai. Schema được quản lý bằng Flyway, Hibernate `ddl-auto: validate`.

## Java package layout

`src/main/java/com/doan1/identity` separates HTTP controllers, request/response DTOs, `entity`, `enums`, `mapper`, `service`, `repository` and security/configuration. Tests are isolated in `src/test/java/com/doan1/identity`.
