# Authentication flow (hiện trạng)

1. Browser gửi auth qua Next.js BFF; BFF giữ access/refresh token trong cookie HttpOnly và không trả token cho JavaScript.
2. Identity xác minh BCrypt password, phát access JWT RS256 và refresh token opaque; account không ACTIVE không đăng nhập được.
3. BFF có thể làm mới và thử lại một lần khi nhận 401 ngoài luồng đăng nhập, làm mới và đăng xuất. Khi đăng xuất với refresh token hợp lệ, Identity thu hồi phiên theo nhóm token của khách hoặc nhà cung cấp. Với Admin, Identity thu hồi toàn bộ phiên làm mới của tài khoản và giữ tài khoản theo DEC-020.
4. Gateway xác minh chữ ký, issuer và audience trên protected routes; service domain tiếp tục kiểm tra role và ownership. `GET /api/reviews/target/{targetId}` cho phép đọc bài đang hiển thị khi chưa đăng nhập.
5. Admin Portal dùng JWT có role `ADMIN`; API keys riêng chỉ dùng cho server-to-server integrations, không đưa vào browser.

**Giới hạn/còn thiếu:** Access JWT stateless còn hiệu lực đến TTL sau logout. API key rotation/expiry, mTLS/service tokens, rate limit toàn cục (Gateway mới giới hạn `/api/auth/**`, 10 request/60 giây theo IP + path), central audit, production secret management và CSRF/threat-model review chưa hoàn tất. Compose defaults chỉ dành cho local development, không dùng production.
