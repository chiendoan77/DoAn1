# Trạng thái phát triển

Ngày đối chiếu source/configuration, full backend tests và frontend checks: 2026-12-02.

## Kiến trúc và inventory

- Backend Maven reactor gồm API Gateway, 1 module `security-common` và 6 Spring Boot services: Identity, Profile, Catalog, Booking, Review và Notification. Marketplace, Payment và security-test-support đã được dọn dẹp/gom gọn.
- Frontend là Next.js App Router/React/TypeScript trong `front-end/`; browser đi qua BFF và API Gateway.
- Các service có dữ liệu sở hữu schema riêng.
- Admin là role/portal, không có `admin-service`; Review có service và database riêng.
- `security-common` chứa `RsaJwtKeyLoader` và `JwtPrincipalService` dùng chung cho tất cả services; không còn bản copy cục bộ tại từng service.
- Inventory source nằm trong [PROJECT_STRUCTURE.md](./PROJECT_STRUCTURE.md).

## Đã triển khai

- **Identity:** đăng nhập/đăng ký, RS256 JWT, issuer/audience, refresh token opaque đã hash, rotation và revoke theo token family; có account status và Admin audit history. Password reset dùng token SHA-256 một lần, hạn 1 giờ, gửi qua SMTP (mặc định tắt bằng `PASSWORD_RESET_EMAIL_ENABLED=false`); endpoint không trả token trong JSON. Admin logout thu hồi mọi refresh session nhưng giữ tài khoản; access JWT đã phát vẫn có hiệu lực đến TTL. Admin có API phân trang tài khoản và giao diện tạm khóa/kích hoạt người dùng tại `/admin/accounts`. **Account lockout:** sau 5 lần đăng nhập sai, tài khoản bị khoá tạm 15 phút; trả HTTP 429; reset khi đăng nhập thành công.
- **API Gateway:** route domain APIs đã có controller, xác minh JWT RS256 cho endpoint được bảo vệ; service tiếp tục authorization theo role. Route `/api/admin/categories/**` đã được bỏ vì Catalog chưa có Admin category controller. Customer profile, Admin booking và Admin review đã được route và bảo vệ.
- **Profile:** sở hữu customer/provider profiles, approval/suspension, provider lookup/eligibility, rating projection và rejection feedback (`rejectionReason`). Danh sách nhà cung cấp công khai hỗ trợ phân trang, tối đa 12 hồ sơ/trang; hỗ trợ tìm kiếm nâng cao đa tiêu chí (`/api/services/providers/search`), Admin liệt kê mọi hồ sơ phân trang (`GET /api/admin/providers`) và tạo hộ hồ sơ nhà cung cấp (`POST /api/admin/providers`). `ReviewSubmitted` được áp dụng idempotent theo review ID. Cập nhật hồ sơ tự động chuyển trạng thái về `PENDING` và xóa lý do từ chối cũ theo DEC-009. **Admin audit log** ghi các hành động: PROVIDER_APPROVED, PROVIDER_REJECTED, ADMIN_CREATE_PROVIDER, PROVIDER_SUSPENDED.
- **Catalog:** category/package CRUD, moderation, giá, Flyway và package outbox; Booking đồng bộ package qua API/DTO. Request tạo/cập nhật gói không hợp lệ trả Problem Detail HTTP 400 với `detail` và lỗi theo từng field; thông báo validation của request tạo gói được Việt hóa. Form provider giới hạn số điện thoại, giá và thời lượng theo DTO.
- **Booking:** tạo từ package APPROVED, xác minh provider qua Profile, lưu package name/price/duration snapshots, lịch sử và provider status transitions. Chặn chồng khung giờ [scheduledAt, endAt); booking mở thứ hai cùng customer/category chờ Admin duyệt (`PENDING_ADMIN_REVIEW`), lần ba bị chặn; status pending giữ quota/slot đến khi approve/reject/khách hủy; row locks serialize quota theo customer/category và slot theo provider. Admin actor/time của quyết định được lưu. Hỗ trợ hủy lịch hẹn qua `/api/bookings/{id}/cancel` (FR-BK-06). `BookingCompleted` và `BookingCancelled` được ghi qua transactional outbox. Hỗ trợ Admin tra cứu/lọc booking, xem booking mở trước đó làm review context và approve/reject qua `/api/admin/bookings` endpoints.
- **Review:** service riêng xác minh eligibility qua Booking; lưu review và phát `ReviewSubmitted` qua outbox. Hỗ trợ người dùng sửa số sao và nhận xét (`PUT /api/reviews/{id}`), Admin kiểm duyệt/ẩn đánh giá (`PATCH /api/admin/reviews/{id}/moderation`) và tra cứu toàn bộ đánh giá (`GET /api/admin/reviews`). **Admin audit log** ghi REVIEW_HIDDEN / REVIEW_UNHIDDEN kèm lý do và adminId.
- **Notification:** nhận Catalog package events, Provider approval/rejection events, `BookingCompleted` và `BookingCancelled`, lưu inbox idempotent. Email opt-in qua `NOTIFICATION_EMAIL_ENABLED`; địa chỉ người nhận được tra cứu từ Identity qua API nội bộ dùng key riêng, gửi SMTP plain text và retry có giới hạn. Lỗi gửi được ghi log, inbox vẫn được giữ; Push/SMS chưa kích hoạt.
- **Frontend/BFF:** booking gắn package, customer profile, provider profile management (`/provider/profile`), notification views; token nằm trong HttpOnly cookies; các request refresh đồng thời dùng chung một lần rotation. SessionProvider kiểm tra cookie phiên qua `GET /api/session` trước khi gọi `/me`, tránh request 401 với visitor không có cookie; endpoint chỉ trả trạng thái boolean, không tiết lộ cookie/token. Sau đăng nhập, AuthForm làm mới SessionProvider để header phản ánh tài khoản; CUSTOMER/PROVIDER mặc định về trang chủ, đường dẫn `next` hợp lệ được giữ lại và ADMIN vào `/admin/providers`. Next.js Proxy xác minh RS256, issuer, audience và role trước khi vào `/admin/*`, `/provider/*`, `/history` và `/account`; API/backend vẫn là lớp authorization có thẩm quyền. BFF proxy hỗ trợ GET/POST/PUT/PATCH/DELETE. Hỗ trợ thao tác hủy lịch hẹn tại `/history`, Admin quản lý hồ sơ nhà cung cấp (`/admin/providers`), kiểm duyệt đánh giá (`/admin/reviews`), tra cứu/lọc và review booking tại `/admin/bookings`, và quản lý trạng thái tài khoản tại `/admin/accounts`. Có loading, not-found, route error và global error pages.
- **Customer experience:** trang chủ bỏ khu vực danh mục và nhà cung cấp nổi bật, không đặt ô tìm kiếm dưới hero; tìm kiếm và điều hướng danh mục trong header vẫn giữ. Link đăng ký đối tác không prefetch CSS form khi chưa được mở. Hỗ trợ mở màn hình soạn thư Gmail tới `support@nhatot.vn` trong tab mới (cần đăng nhập Gmail để gửi; email thực tế chưa được kiểm chứng). Chọn nhà cung cấp mở popup chứa các gói dạng card và form ngày/giờ, địa chỉ, mô tả; khách chưa đăng nhập được nhắc đăng nhập hoặc đăng ký. Payload và luồng booking hiện có được giữ nguyên. Khách hàng cập nhật tên hiển thị, số liên hệ và địa chỉ mặc định tại trang `/account`, tách khỏi lịch sử hoạt động `/history`; provider quản lý hồ sơ riêng tại `/provider/profile` kèm xác nhận chuyển về PENDING. Đặt lịch lấy địa chỉ từ hồ sơ; người dùng có thể xem và hủy lịch hẹn kèm lý do.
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
- API keys riêng bảo vệ các giao tiếp nội bộ. Tất cả 6 cặp local đang dùng được xác minh khớp giữa hai service và dài đúng 32 ký tự; `REVIEW_PROFILE_API_KEY` cũng dài 32 ký tự nhưng chưa có caller Review đang hoạt động. `REVIEW_MIGRATION_API_KEY` tiếp tục unset để endpoint migration fail-closed. Production mTLS/secret management chưa xác minh.

## Kiểm thử và xác minh

- **Docker Compose runtime & RabbitMQ:** Project cô lập G5 được build và khởi động cùng profile `mail`: 14 containers chạy; mọi container có healthcheck đều healthy. Gateway health, frontend và Mailpit trả HTTP 200. Đã kiểm thử gửi/nhận message qua RabbitMQ topic exchange `doan1.events` thành công vào database (MAN-003). RabbitMQ management và Grafana đã được cấu hình credential `admin / admin123`.
- Service API keys: thay 7 khóa ngẫu nhiên local bằng chuỗi 32 ký tự (8 biến môi trường, trong đó Catalog–Booking dùng chung một khóa); xác minh khớp ở Profile–Identity, Booking–Profile, Catalog–Profile, Catalog–Booking, Review–Booking và Notification–Identity. Khóa Review→Profile được cấu hình 32 ký tự nhưng chưa có caller đang hoạt động; migration key không bật.
- Recreate Identity, Profile, Catalog, Booking, Review và Notification; tất cả healthy. Probe endpoint nội bộ với UUID không tồn tại xác nhận các khóa vượt qua authentication (404/400 ở các endpoint thử). Probe Catalog→Profile trả 503 do Identity client ánh xạ lỗi account không tồn tại; cùng endpoint trả 401 với khóa sai, xác nhận khóa hợp lệ đã qua kiểm tra. Không thay database/volume; SMTP delivery chưa kiểm chứng.
- Đã cài Apache Maven 3.10.2 ở phạm vi user trên máy phát triển; JDK đang dùng là 25.0.3. `mvn test` toàn reactor mới nhất (2026-12-02): BUILD SUCCESS, 63 tests pass trên 7 service/API Gateway modules; `security-common` và parent không có test. Báo cáo nằm trong `back-end/<module>/target/surefire-reports/`.
- Số test theo module: API Gateway 7, Identity 13, Profile 12, Catalog 8, Review 4, Booking 7 (gồm 2 contract tests), Notification 12; không có failure/error/skip. Mail health indicator bị tắt vì SMTP là kênh tùy chọn, không phải readiness dependency.
- Frontend mới nhất (2026-12-02): lint và typecheck pass, Vitest 63/63 trên 15 test files; production build pass ở lần xác minh 2026-12-01, chưa chạy lại cho thay đổi này. Screenshot capture 1/1 với bộ ảnh 13 trạng thái. Browser kiểm tra homepage sau khi bỏ session request ẩn danh và tắt prefetch: không có console warning/error, không còn CSS preload registration. Playwright E2E có 2 test body pass nhưng teardown không kết thúc sạch, nên trạng thái tổng thể là **NOT_RUN**, không tính là đã xác minh. [TEST_CASES.csv](./TEST_CASES.csv) là sổ theo dõi test cases; browser/runtime/SMTP evidence được ghi riêng theo từng case.
- Desktop auth `/register` và `/login` đã chuyển sang layout hai cột 50/50, cùng component auth, input icon bên trong và role card hai trạng thái.
- Playwright Chromium E2E: hai test body (booking dùng API mock và redirect khi truy cập Admin chưa đăng nhập) pass, nhưng runner teardown không kết thúc sạch; ghi nhận **NOT_RUN**, không xác minh CLI exit. Screenshot capture chạy lại 1/1; từng ghi nhận cảnh báo hydration ở ô tìm kiếm header, chưa chặn kết quả capture.
- k6 production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, 0 lỗi HTTP, p95 82 ms với tối đa 5 VU trên Next.js dev server cục bộ (2026-11-30). Đây là kiểm tra response trang web, không đo backend hay production capacity. CI chạy smoke trên production build frontend sau mỗi push/PR; k6 booking-load chưa được tích hợp vào CI.

## Chưa triển khai hoặc chưa xác minh

- Reschedule và status history.
- Payment lifecycle/saga (được hoãn), push/SMS và centralized logs.
- Email notification và password-reset đã được kiểm chứng với Mailpit trên stack Compose cô lập (2026-12-01); SMTP thật/Gmail chưa được cấu hình hoặc xác minh.
- Next.js Proxy cần `JWT_PUBLIC_KEY_BASE64`; Compose lấy giá trị từ `.env`. Khi chưa cấu hình public key, protected route trả 503 fail-closed thay vì tin JWT chưa xác minh.
- Slot overlap và repeat quota/hold đã được chốt và triển khai theo DEC-007. Slot timezone/boundaries và complaint workflow/context riêng còn mở; xem OQ-005/010/017.
- Pact suite; `CatalogClientContractTests` là focused client contract test, không phải Pact. Playwright chỉ xác minh UI với API mock, chưa xác minh tích hợp backend thực.
- Compose runtime đã được xác minh trên project cô lập với profile `mail`; MySQL migration rehearsal, production deployment, và runtime metrics/tracing qua Prometheus/Grafana/Jaeger chưa được xác minh.
- Chưa có baseline/capacity benchmark thực tế cho backend hoặc production; k6 hiện đo response trang frontend, không gửi booking.

Không xem cấu hình, route hoặc skeleton là bằng chứng feature đã hoàn tất; các policy booking còn mở vẫn cần chốt/triển khai riêng.
