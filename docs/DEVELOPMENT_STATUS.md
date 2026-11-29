# Trạng thái phát triển

Ngày đối chiếu source/configuration, full backend tests và frontend checks: 2026-11-30.

## Kiến trúc và inventory

- Backend Maven reactor gồm API Gateway, 1 module `security-common` và 6 Spring Boot services: Identity, Profile, Catalog, Booking, Review và Notification. Marketplace, Payment và security-test-support đã được dọn dẹp/gom gọn.
- Frontend là Next.js App Router/React/TypeScript trong `front-end/`; browser đi qua BFF và API Gateway.
- Các service có dữ liệu sở hữu schema riêng.
- Admin là role/portal, không có `admin-service`; Review có service và database riêng.
- `security-common` chứa `RsaJwtKeyLoader` và `JwtPrincipalService` dùng chung cho tất cả services; không còn bản copy cục bộ tại từng service.
- Inventory source nằm trong [PROJECT_STRUCTURE.md](./PROJECT_STRUCTURE.md).

## Đã triển khai

- **Identity:** đăng nhập/đăng ký, RS256 JWT, issuer/audience, refresh token opaque đã hash, rotation và revoke theo token family; có account status và Admin audit history. Hỗ trợ quy trình quên mật khẩu và đặt lại mật khẩu bằng mã băm SHA-256 dùng một lần, hạn 1 giờ (`POST /api/auth/forgot-password`, `POST /api/auth/reset-password`). Logout bằng refresh token hợp lệ của bất kỳ tài khoản `ADMIN` nào xóa tất cả refresh sessions và account trong transaction; access JWT đã phát vẫn có hiệu lực đến TTL. **Account lockout:** sau 5 lần đăng nhập sai, tài khoản bị khoá tạm 15 phút; trả HTTP 429; reset khi đăng nhập thành công.
- **API Gateway:** route domain APIs, xác minh JWT RS256 cho endpoint được bảo vệ; service tiếp tục authorization theo role. Customer profile, Admin booking và Admin review đã được route và bảo vệ.
- **Profile:** sở hữu customer/provider profiles, approval/suspension, provider lookup/eligibility, rating projection và rejection feedback (`rejectionReason`). Danh sách nhà cung cấp công khai hỗ trợ phân trang, tối đa 12 hồ sơ/trang; hỗ trợ tìm kiếm nâng cao đa tiêu chí (`/api/services/providers/search`) và Admin tạo hộ hồ sơ nhà cung cấp (`POST /api/admin/providers`). `ReviewSubmitted` được áp dụng idempotent theo review ID. Cập nhật hồ sơ tự động chuyển trạng thái về `PENDING` và xóa lý do từ chối cũ theo DEC-009. **Admin audit log** ghi các hành động: PROVIDER_APPROVED, PROVIDER_REJECTED, ADMIN_CREATE_PROVIDER, PROVIDER_SUSPENDED.
- **Catalog:** category/package CRUD, moderation, giá, Flyway và package outbox; Booking đồng bộ package qua API/DTO.
- **Booking:** tạo từ package APPROVED, xác minh provider qua Profile, lưu package name/price/duration snapshots, lịch sử và provider status transitions. Chặn chồng khung giờ [scheduledAt, endAt) nửa mở (FR-BK-04) và giới hạn tối đa 2 booking đang mở theo danh mục (FR-BK-05). Hỗ trợ hủy lịch hẹn qua `/api/bookings/{id}/cancel` (FR-BK-06). `BookingCompleted` và `BookingCancelled` được ghi qua transactional outbox. Hỗ trợ Admin tra cứu toàn bộ booking kèm lọc trạng thái và phân trang qua `GET /api/admin/bookings` (FR-BK-07).
- **Review:** service riêng xác minh eligibility qua Booking; lưu review và phát `ReviewSubmitted` qua outbox. Hỗ trợ người dùng sửa số sao và nhận xét (`PUT /api/reviews/{id}`), Admin kiểm duyệt/ẩn đánh giá (`PATCH /api/admin/reviews/{id}/moderation`) và tra cứu toàn bộ đánh giá (`GET /api/admin/reviews`). **Admin audit log** ghi REVIEW_HIDDEN / REVIEW_UNHIDDEN kèm lý do và adminId.
- **Notification:** nhận Catalog package events, Provider approval/rejection events, `BookingCompleted` và `BookingCancelled`, lưu inbox idempotent. Tích hợp interface `NotificationChannel` và kênh `EmailNotificationChannel` (bật/tắt bằng biến môi trường `NOTIFICATION_EMAIL_ENABLED`) cho phép gửi email thông báo ra ngoài ứng dụng. Push/SMS chưa kích hoạt.
- **Frontend/BFF:** booking gắn package, customer profile, provider profile management (`/provider/profile`), notification views; token nằm trong HttpOnly cookies. BFF proxy hỗ trợ GET/POST/PUT/PATCH/DELETE. Hỗ trợ thao tác hủy lịch hẹn tại `/history`.
- **Customer experience:** trang chủ bỏ khu vực danh mục và nhà cung cấp nổi bật, không đặt ô tìm kiếm dưới hero; tìm kiếm và điều hướng danh mục trong header vẫn giữ. Hỗ trợ mở email `support@nhatot.vn`. Chọn nhà cung cấp mở popup chứa các gói dạng card và form ngày/giờ, địa chỉ, mô tả; khách chưa đăng nhập được nhắc đăng nhập hoặc đăng ký. Payload và luồng booking hiện có được giữ nguyên. Khách hàng có thể cập nhật tên hiển thị, số liên hệ, địa chỉ mặc định và avatar HTTPS từ menu tài khoản. Đặt lịch lấy địa chỉ từ hồ sơ; provider có màn hình sửa hồ sơ riêng kèm xác nhận chuyển về PENDING; xem và hủy lịch hẹn kèm lý do.
- **Payment:** adapter registry skeleton; payment lifecycle, `PaymentSucceeded`, webhook/refund/idempotency và saga được hoãn theo yêu cầu.
- **security-common refactor (DEC-017):** `JwtPrincipalService` được gom vào `security-common`; 6 bản duplicate đã xóa; 8 controller đã cập nhật import; `mvn compile` 9 module — BUILD SUCCESS.
- **notification-service refactor:** Thêm `NotificationService` layer; `NotificationController` và các consumers không còn inject repository trực tiếp.
- **review-service:** Thêm `ReviewExceptionHandler` (`@RestControllerAdvice`) trả RFC 7807 cho `ResponseStatusException`, `MethodArgumentNotValidException` và `DataIntegrityViolationException`.
- **payment-service (DEC-019):** Đã loại bỏ hoàn toàn khỏi backend reactor, docker-compose và gateway routing.
- **marketplace-service (DEC-018):** Đã loại bỏ hoàn toàn (chấp nhận bắt đầu dữ liệu từ đầu); không còn service, schema hay route nào liên quan.
- **Nginx reverse proxy:** Cấu hình mẫu tại `docker/nginx/nginx.conf`; service `nginx` trong `docker-compose.yml` với Docker Profile `nginx` (không bật mặc định). TLS, security headers, proxy upstream đã cấu hình đầy đủ.

## Persistence và vận hành

- Identity, Profile, Catalog, Booking, Review và Notification dùng Flyway với Hibernate `ddl-auto: validate`.
- Booking/Catalog/Profile/Review đặt timeout 2 giây cho kết nối và 3 giây cho phản hồi HTTP liên service.
- Gateway có kiểm tra role theo prefix, rate limit cho `/api/auth/**` và security headers.
- Booking có optimistic locking, exception handler, index trạng thái/thời gian (`idx_bookings_provider_slot`, `idx_bookings_customer_category_status`), tính toán `end_at` và kiểm tra trùng gói/thời gian.
- Booking/Review/Notification hỗ trợ phân trang `page`/`size` tối đa 100.
- Booking/Review/Catalog outbox events được dùng cho luồng đã triển khai; không có transaction xuyên service. Payment event/saga chưa làm.
- Compose định nghĩa RabbitMQ, Prometheus, Grafana và Jaeger. Metrics/tracing đã cấu hình nhưng chưa xác minh runtime; centralized log collection chưa tích hợp.
- API keys riêng bảo vệ một số giao tiếp nội bộ; production mTLS/secret management chưa xác minh.

## Kiểm thử và xác minh

- **Docker Compose runtime & RabbitMQ:** Toàn bộ 13 containers khởi động thành công và healthy (MAN-013). Đã kiểm thử gửi/nhận message qua RabbitMQ topic exchange `doan1.events` thành công vào database (MAN-003). RabbitMQ management và Grafana đã được cấu hình credential `admin / admin123`.
- `mvn compile` toàn bộ reactor sau khi xóa marketplace, payment và gom security-test-support: BUILD SUCCESS.
- `mvn clean test` trên toàn bộ reactor: API Gateway (6/6 PASS), Identity (11/11 PASS gồm lockout test), Profile (10/10 PASS gồm admin audit log), Catalog (7/7 PASS), Review (4/4 PASS gồm audit log verify), Booking (6/6 PASS), Notification (8/8 PASS). **Tổng: 53/53 backend tests PASS 100%** (2026-11-30).
- [TEST_CASES.csv](./TEST_CASES.csv) có 101 test cases: 59 `PASS`, 12 `NOT_RUN`, 2 `NOT_IMPLEMENTED`, 28 `PLANNED`.
- Desktop auth `/register` và `/login` đã chuyển sang layout hai cột 50/50, cùng component auth, input icon bên trong và role card hai trạng thái.
- Frontend lint/typecheck pass; production build pass với Next.js Turbopack tạo 18 static/partial/dynamic routes.
- Vitest: đã thêm kiểm thử auth form, component UI và booking history; kết quả lần chạy G7: 23 tests, 23 PASS.
- Playwright Chromium E2E chạy đạt 1/1 với API mock; screenshot capture chạy đạt 1/1 và tạo đủ bộ ảnh tại `docs/screenshots/`: trang chủ, danh mục dịch vụ, đăng ký, đăng nhập, cửa sổ đặt lịch đã điền, ADMIN duyệt hồ sơ và xác nhận duyệt (2026-11-30).
- k6 production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, 0 lỗi HTTP, p95 82 ms với tối đa 5 VU trên Next.js dev server cục bộ (2026-11-30). Đây là kiểm tra response trang web, không đo backend hay production capacity. CI được cấu hình chạy smoke trên production build frontend sau mỗi push/PR.

## Chưa triển khai hoặc chưa xác minh

- Reschedule và status history.
- Payment lifecycle/saga (được hoãn), push/SMS và centralized logs.
- Pact suite; `CatalogClientContractTests` là focused client contract test, không phải Pact. Playwright chỉ xác minh UI với API mock, chưa xác minh tích hợp backend thực.
- Full runtime Compose, MySQL migration rehearsal, production deployment, và runtime Prometheus/Grafana/Jaeger chưa được xác minh.
- Chưa có baseline/capacity benchmark thực tế cho backend hoặc production; k6 hiện đo response trang frontend, không gửi booking.

Không xem cấu hình, route hoặc skeleton là bằng chứng feature đã hoàn tất; các policy booking còn mở vẫn cần chốt/triển khai riêng.
