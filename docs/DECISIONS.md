# Quyết định và đề xuất kiến trúc

Đối chiếu ngày 29/12/2026 với backend tại `72dee6f` và cập nhật DEC-006, DEC-012 theo bản sửa sau [kiểm chứng trên web và Gateway](./WEB_VERIFICATION_2026-12-29.html). Những chính sách còn mở vẫn cần được xác nhận.

## DEC-033 — Phân tách nghiệp vụ và giao tiếp HTTP trong backend

- **Trạng thái** Đã áp dụng ngày 2026-12-28.
- **Quyết định** Controller nhận request và xác thực, chuyển xử lý dữ liệu sang service. Các lời gọi liên dịch vụ của luồng nghiệp vụ đi qua interface do bên gọi định nghĩa trong `port`. Client triển khai interface. Nghiệp vụ dùng `BusinessException` và `ErrorCode`, tầng HTTP ánh xạ lỗi sang phản hồi hiện hành.
- **Phạm vi** Giữ Spring Data, JPA và transaction trong từng module. Gateway và Backup tiếp tục phụ trách giao tiếp và vận hành. Không tạo thêm dịch vụ triển khai hay thay đổi schema sở hữu.
- **Lý do** Có thể kiểm tra quy tắc nghiệp vụ độc lập với cách trả lỗi HTTP và tách lời gọi mạng khỏi đoạn giữ khóa đặt lịch.

## DEC-032 — Tổ chức frontend theo MVVM trong từng tính năng

- **Trạng thái** Đã triển khai ngày 2026-12-25.
- **Quyết định** Giữ route, layout và BFF trong Next.js App Router. View hiển thị dữ liệu và xử lý tương tác DOM. ViewModel dùng hook React để quản lý trạng thái và điều phối thao tác. Model chứa quy tắc dữ liệu và giao tiếp API qua client chung. Các màn hình có thể dùng chung Model hoặc ViewModel trong `shared/`.
- **Lý do** Có thể kiểm thử cách tạo request và chuyển trạng thái độc lập với JSX. Cách chia theo tính năng giữ các phần của một màn hình gần nhau. Các service backend tiếp tục chịu trách nhiệm xác thực và phân quyền.

## DEC-030 — Thời gian được truyền qua Clock, không đọc trong entity

- **Trạng thái:** Đã triển khai; merge vào `main` qua PR #38 (merge commit `a8517f0`).
- **Quyết định:** Mọi service lấy thời điểm hiện tại qua bean `java.time.Clock` do `com.doan1.time.ClockConfiguration` (common) cung cấp. Service nhận `Clock` qua constructor. Entity không gọi `Instant.now()` và không nhận `Clock`; thời điểm được truyền vào constructor hoặc method như tham số `Instant`. Ngoại lệ có chủ ý là `System.nanoTime()` dùng để tính timeout đơn điệu.
- **Lý do:** Các quy tắc phụ thuộc thời gian (khóa đăng nhập, hết hạn mã và token, thời điểm outbox) cần kiểm thử được bằng thời điểm cố định. Entity không tự đọc đồng hồ giữ logic nghiệp vụ thuần và dễ kiểm thử.
- **Hệ quả:** Constructor và method của entity thay đổi chữ ký; mỗi `@SpringBootApplication` phải import `ClockConfiguration`. Test có thể truyền `Clock` cố định; hành vi nghiệp vụ không đổi.

## DEC-029 — Một bảng màu nâu/be cho giao diện

- **Trạng thái** Đã triển khai.
- **Quyết định** Dùng nâu `#795548` làm màu chủ đạo, nền sáng `#F7F7F7`, thẻ trắng và chữ `#222222`. Các biến màu trong `globals.css` và các tệp CSS được nhập từ đó áp dụng cho cả Admin. Chế độ tối theo cài đặt thiết bị. Màu trạng thái phân biệt thành công, cảnh báo, nguy hiểm và thông tin.
- **Lý do** Một bộ biến màu dùng chung giúp duy trì độ tương phản và giữ các thao tác nhất quán giữa các vai trò.

## DEC-028 — R2 restore key tùy chọn và không có restore ghi đè primary

- **Trạng thái:** Đã triển khai.
- **Phạm vi 1C ngày 2026-12-27.** PITR độc lập chỉ đọc các object đã có trên R2, không xoay log ở primary. Mốc giờ dùng để tìm điểm dừng theo giao dịch. Chỉ phát lại theo vị trí đã xác minh. Chỉ cấp quyền phát lại và thiết lập biến phiên trong project PITR mới. Không tự hạ điểm dừng hoặc chuyển sang `FULL_ONLY` khi thiếu bằng chứng.
- **Phạm vi ngày 2026-12-27.** Với `FULL_ONLY` độc lập (1B), chỉ CLI có đường ra R2 và dùng cặp khóa đọc. MySQL mới ở mạng nội bộ riêng. CLI không nhận mật khẩu root, chỉ dùng tài khoản nạp giới hạn và yêu cầu phê duyệt kế hoạch gắn với UUID. Nếu nạp dở, giữ nguyên volume và thử trên project mới. Luồng Admin hiện hữu giữ nguyên.
- **Phạm vi ngày 2026-12-26.** Quy tắc dùng khóa chính thay thế chỉ áp dụng cho worker và API Admin hiện hữu. Lệnh độc lập `recovery check` (1A) bắt buộc có cặp khóa restore riêng để môi trường phục hồi không cần nhận khóa ghi. Lệnh chỉ kiểm tra cấu hình và đích MySQL mới trên mạng cách ly, chưa kết nối R2. Giữ nguyên DEC-027.
- **Quyết định** Worker và API Admin dùng khóa ghi để đọc khi cả hai biến `R2_RESTORE_*` đều trống. Nếu chỉ có một biến, mở kết nối đọc báo `R2_CONFIGURATION_INVALID`. Khi thiếu hoặc dùng trùng khóa, worker cảnh báo `R2_RESTORE_KEY_NOT_SEPARATE`. Worker chặn ghi vào bucket ảnh. CLI độc lập luôn yêu cầu cả hai biến khóa đọc.
- **Đích khôi phục** Full Restore và PITR chỉ nạp vào MySQL phục hồi. Việc chuyển dữ liệu sau xác minh phải theo [quy trình vận hành](./BACKUP_RECOVERY.md) và DEC-027.
- **Vận hành** Trước khi ghi backup thật, tách khóa ghi, khóa đọc phục hồi và khóa ảnh theo [hướng dẫn bảo mật](./SECURITY.md#kho-backup-và-dữ-liệu-phục-hồi). Cơ chế dùng lại khóa khi đọc chỉ phục vụ tương thích.

## DEC-031: Gộp các module chung thành `common` và tối ưu chất lượng backend (2026-12-16)
- **Trạng thái:** Đã triển khai và xác minh.
- **Quyết định:** Gộp 5 module chung cũ (`events-common`, `common-client`, `api-common`, `outbox-common`, `security-common`) thành một module `common` duy nhất với các dependency tùy chọn (`<optional>true</optional>`). Áp dụng `GlobalCommonExceptionHandler` chuẩn hóa lỗi trả về với trường `code` (enum `ErrorCode`), tích hợp `PaginationUtils` giới hạn kích thước trang từ 1 đến 100 ở các nơi dùng `safeSize`, và kiểm quyền quản trị/provider tự động qua annotation `@RequiresRole`.
- **Lý do:** Giảm độ phức tạp của Maven reactor, tối ưu thời gian build và Docker context, đồng thời đảm bảo tính nhất quán về kiểm quyền và xử lý ngoại lệ trên toàn bộ hệ thống backend.

## DEC-001 — Không tạo Admin service theo mặc định

- **Trạng thái:** Đã xác nhận.
- **Quyết định:** Admin là role/portal; thao tác thuộc domain service sở hữu dữ liệu. Không tạo service CRUD tổng hợp hoặc cho service truy cập database service khác.
- **Lý do:** Giữ ownership nhất quán, giảm deployables và không phân chia chỉ theo role.

## DEC-002 — Bốn business services ban đầu

- **Trạng thái** Mốc thiết kế ban đầu. DEC-008, DEC-011, DEC-012, DEC-018 và DEC-019 thay đổi danh sách dịch vụ. Hiện có Identity, Profile, Catalog, Booking, Review và Notification. Backup phụ trách vận hành theo DEC-022.
- **Quyết định:** Identity & Access, Marketplace, Booking, Payment; API Gateway là edge component.
- **Lý do:** Giữ domain boundaries rõ; Payment cần hỗ trợ nhiều payment providers. Profile, Catalog và Notification được thêm sau theo các quyết định mới.

## DEC-003 — Không thêm broker/cache trước use case

- **Trạng thái:** Superseded một phần bởi DEC-012.
- **Quyết định:** Bắt đầu giao tiếp đồng bộ; chưa thêm Kafka/RabbitMQ/Redis.
- **Phạm vi hiện tại** RabbitMQ chuyển sự kiện từ bốn dịch vụ tới Notification, Profile và Catalog theo DEC-012.

## DEC-004 — Payment provider adapters

- **Trạng thái:** Đã bị thay thế bởi DEC-019 (payment-service bị loại bỏ).
- **Quyết định:** Payment service dùng adapter abstraction; có thể bật nhiều provider/method đồng thời. Thêm adapter không yêu cầu tắt toàn bộ module/payment methods đang chạy.
- **Còn mở:** Provider/gateway cụ thể, callback/signature, refund/settlement và rollout.

## DEC-005 — Bảo vệ Admin API

- **Trạng thái:** Người dùng đã chọn.
- **Quyết định:** Admin Portal dùng JWT với role ADMIN; API key chỉ cho server-to-server integration, không đưa vào browser.
- **Còn mở:** Key scope, provisioning, rotation/expiry, audit.

## DEC-006 — Review hai chiều

- **Trạng thái:** Người dùng đã chọn.
- **Quyết định:** Khách hàng và provider đánh giá nhau sau khi booking hoàn tất; mỗi bên tối đa một review cho mỗi booking.
- **Đã triển khai** Từ [lịch sử hoạt động](./WEB_VERIFICATION_2026-12-29.html#retest-17), người viết có thể sửa số sao và nhận xét khi đánh giá đang hiển thị. Admin có thể ẩn hoặc hiện lại và Review ghi nhật ký. Xóa đánh giá, quy trình tranh chấp và tiêu chí kiểm duyệt vẫn mở theo [OQ-009 và OQ-020](./requirements/open-questions.md).

## DEC-007 — Slot overlap và booking lặp

- **Trạng thái:** Đã xác nhận; hold booking thứ hai được người dùng chốt ngày 2026-11-30.
- **Quyết định:** Provider chỉ bận ở slot bị trùng. Mỗi khách tối đa hai booking đang mở trong cùng category. Booking mở thứ hai chuyển `PENDING_ADMIN_REVIEW`, giữ chỗ và quota đến khi Admin approve (chuyển `REQUESTED`) hoặc reject (`REJECTED`); lần thứ ba bị chặn. `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED` là open statuses; `REJECTED`, `CANCELLED`, `COMPLETED` giải phóng quota. Các request tạo đồng thời phải serialize quota theo customer/category và slot theo provider.
- **Hành vi hiện tại** Booking nhận `scheduledAt` kiểu `OffsetDateTime` trong tương lai, tính giờ kết thúc theo số phút của gói và kiểm tra giao nhau theo `[scheduledAt, endAt)`. Hai lịch liền kề không xung đột trong truy vấn hiện tại. Web nhập và hiển thị theo `Asia/Ho_Chi_Minh`.
- **Hủy lịch** Khách đặt, nhà cung cấp được gán hoặc Admin có thể hủy ở cả ba trạng thái mở. API nhận lý do tùy chọn và phát `BookingCancelled`. Duyệt lịch thứ hai vẫn giữ chỗ và hạn mức vì `REQUESTED` là trạng thái mở.
- **Còn mở** Chính sách múi giờ và biên thời gian của nghiệp vụ, quy trình khiếu nại và dữ liệu Admin được xem khi xử lý khiếu nại. Màn hình xét duyệt lịch lặp hiện chỉ có lịch chờ duyệt và lịch mở trước đó nếu còn.

## DEC-008 — Review là service riêng, eligibility thuộc Booking

- **Trạng thái:** Đã triển khai ở mức API, database riêng và event outbox.
- **Quyết định** Booking xác nhận lịch `COMPLETED` và người đánh giá là bên tham gia. Đích đánh giá là mã hồ sơ nhà cung cấp nếu khách viết, hoặc mã tài khoản khách nếu nhà cung cấp viết. Review lưu đánh giá và ghi sự kiện trong cùng giao dịch sau khi kiểm tra điều kiện với Booking.
- **Quyền đọc** Gateway cho phép `GET /api/reviews/target/{targetId}` không cần JWT. Review chỉ trả bài đang hiển thị qua `PublicReviewResponse`, loại mã tài khoản người viết và mã lịch hẹn. `/mine` và thao tác ghi yêu cầu xác thực. Kiểm duyệt yêu cầu `ADMIN`. Xem [hợp đồng Review](./services/review/README.md).
- **Lý do:** Review có vòng đời và lưu lượng thay đổi riêng; Profile sở hữu rating projection, Booking sở hữu trạng thái/participant. Không chia sẻ database hoặc entity.

## DEC-009 — Provider sửa hồ sơ phải được duyệt lại

- **Trạng thái:** Đã xác nhận.
- **Quyết định:** Provider chỉ cập nhật profile gắn với account của chính mình. Mỗi lần cập nhật đưa profile về `PENDING`; toàn bộ profile bị ẩn khỏi truy vấn public cho tới khi Admin duyệt lại.
- **Lý do:** Không để nội dung mới chưa kiểm duyệt hiển thị và cũng không tiếp tục hiển thị nội dung cũ sau khi provider đã gửi chỉnh sửa.
- **Ngoại lệ:** Đăng ký thêm category là yêu cầu kiểm duyệt riêng theo DEC-021; không cập nhật nội dung profile và không làm ẩn category đã duyệt.
- **Phạm vi hiển thị** Khi hồ sơ chờ duyệt lại, Profile ẩn hồ sơ khỏi tra cứu công khai. Catalog vẫn có thể liệt kê gói đã duyệt. Booking kiểm tra lại hồ sơ trước khi tạo lịch. Đình chỉ là thao tác riêng có sự kiện gửi Catalog theo DEC-012.

## DEC-010 — Provider packages cần Admin duyệt

- **Trạng thái** Đã xác nhận. Ngày 2026-12-28 chốt cách lưu trữ khi xóa gói trong Catalog.
- **Phạm vi giai đoạn 8** Chủ sở hữu có vai trò PROVIDER và đúng phiên bản được lưu trữ gói `DRAFT` hoặc `REJECTED`. Không xóa vật lý. Giữ nội dung và trạng thái trước khi lưu trữ, ghi `archived_at`, tăng phiên bản và ghi hành động `DELETED` cùng tài khoản thực hiện trong một giao dịch. Không sử dụng `INACTIVE` cho thao tác này.
- **Quyền truy cập** Gói đã lưu trữ không xuất hiện trong danh sách, tìm kiếm, chi tiết hoặc API lấy gói cho Booking. Chỉ ADMIN được tra lịch sử theo mã gói, kể cả với bản ghi `DELETED` còn lại sau khi xóa cứng ở phiên bản cũ. Không tự dựng lại gói, không sửa lịch hẹn cũ. Quyết định chỉ áp dụng cho gói dịch vụ của Catalog.
- **Quyết định:** Provider tạo/sửa/archive gói dịch vụ; giá là VND nguyên số, phone theo gói được hiển thị sau duyệt; sửa gói APPROVED đưa về `PENDING_APPROVAL`; xóa là archive. Admin moderation thuộc Catalog.
- **Ranh giới:** Catalog sở hữu package, category, giá và moderation; Profile sở hữu provider profile. Booking liên kết package và lưu price snapshot theo DEC-015.
- **Implementation note:** Workflow, API và migration có trong `catalog-service`; xem [Catalog service docs](./services/catalog/README.md) và [development status](./DEVELOPMENT_STATUS.md).

## DEC-011 — Profile sở hữu customer/provider profile và rating projection

- **Trạng thái:** Đã xác nhận và triển khai.
- **Quyết định** Profile sở hữu hồ sơ khách hàng, hồ sơ nhà cung cấp, trạng thái duyệt, đình chỉ và điểm tổng hợp. Đã bỏ luồng nhập Marketplace theo DEC-018. Profile lưu điểm, trạng thái ẩn và thời điểm sự kiện theo mã đánh giá. Sự kiện cũ hoặc trùng không cộng lại điểm, khi trùng thời điểm thì ưu tiên ẩn.
- **Đối soát** `POST /api/admin/providers/reconciliation` yêu cầu ADMIN. Profile đọc từng trang trạng thái đánh giá từ Review, bỏ qua hồ sơ không tồn tại rồi phát lại trạng thái của các nhà cung cấp đang bị đình chỉ. Xem [quy trình đối soát](./services/profile/README.md#sự-kiện).

## DEC-012 — Domain events qua transactional outbox

- **Trạng thái** Catalog, Profile, Booking và Review đã triển khai outbox. Thanh toán và saga vẫn hoãn.
- **Quyết định** Dịch vụ ghi sự kiện cùng giao dịch với thay đổi nghiệp vụ. Sau khi RabbitMQ xác nhận, publisher mới đánh dấu đã gửi. Consumer xử lý được bản tin giao lặp.
- **Người nhận sự kiện gói** Trong `PackageEvent`, `providerId` nhận diện hồ sơ và `providerAccountId` nhận diện tài khoản sở hữu gói. Notification dùng mã tài khoản cho kết quả duyệt, từ chối và ngừng hoạt động. Gửi duyệt và gửi lại vẫn đi tới Admin. Xem [WEB-05](./WEB_VERIFICATION_2026-12-29.html#retest-05).
- **Phạm vi** Notification nhận vòng đời gói từ Catalog, quyết định hồ sơ và danh mục từ Profile, `BookingCompleted` và `BookingCancelled` từ Booking. Catalog nhận sự kiện đình chỉ hoặc mở khóa từ Profile. Profile nhận `ReviewSubmitted` khi tạo hoặc sửa và `ReviewVisibilityChanged` khi thay đổi trạng thái ẩn. Xem [luồng giao tiếp](./architecture/communication-flow.md).

## DEC-013 — Flyway migration có baseline

- **Trạng thái** Identity, Profile, Catalog, Booking, Review và Notification có migration riêng. Marketplace đã được gỡ theo DEC-018.
- **Quyết định** Hibernate dùng `ddl-auto: validate`. Chỉ Identity và Booking bật `baseline-on-migrate` trong `application.yml`, lần lượt ở phiên bản `0` và `1`.
- **Giới hạn kiểm chứng:** Chưa chạy nâng cấp thực tế trên một bản sao MySQL production; cần backup và dry-run trước rollout.

## DEC-014 — RS256 và refresh-token rotation

- **Trạng thái:** Đã triển khai.
- **Quyết định:** Identity ký JWT bằng RS256 private key; Gateway/services chỉ cần public key. Token có issuer/audience; refresh token opaque được lưu dưới dạng SHA-256 hash, rotate khi dùng và revoke theo family khi phát hiện replay.
- **Giới hạn:** Access JWT stateless còn hiệu lực đến TTL sau logout; không có denylist/thu hồi tức thời access token.

## DEC-015 — Booking gắn với Catalog package snapshot; Payment hoãn

- **Trạng thái:** Booking/package đã triển khai; Payment lifecycle/saga hoãn theo yêu cầu.
- **Quyết định:** Booking nhận `packageId`, kiểm tra gói APPROVED và provider qua Catalog/Profile, rồi lưu snapshot tên, giá và thời lượng. Booking completion và review submission dùng outbox; không có giao dịch database xuyên service.
- **Ngoài phạm vi hiện tại:** Payment lifecycle/webhooks/refunds/idempotency, `PaymentSucceeded` và saga đặt lịch-thanh toán-xác nhận.

## DEC-016 — Logout xóa mọi tài khoản Admin

- **Trạng thái:** Superseded bởi DEC-020 (2026-11-30); nội dung dưới đây ghi quyết định lịch sử.
- **Quyết định:** Logout bằng refresh token còn hiệu lực của tài khoản `ADMIN` sẽ thu hồi/xóa toàn bộ refresh-token sessions của chính account đó, sau đó xóa account trong cùng transaction. Logout bằng token không hợp lệ không xóa account; logout CUSTOMER/PROVIDER chỉ thu hồi family hiện tại như trước.
- **Hệ quả:** Admin nào đăng xuất thì account đó bị xóa; Admin khác không bị ảnh hưởng và chỉ bị xóa khi chính họ đăng xuất. Cần bootstrap lại account đã bị xóa. Access JWT đã phát chưa bị denylist và còn hiệu lực tới hết TTL; account deletion không thu hồi tức thời access JWT ở các service chỉ xác minh chữ ký/claims.
- **Lý do:** Theo yêu cầu xóa tài khoản Admin sau logout. Hành vi này cố ý áp dụng cho tất cả Admin, không chỉ tài khoản bootstrap.

## DEC-017 — JwtPrincipalService tập trung trong security-common

- **Trạng thái** Đã triển khai ngày 21/11/2026. Tên module ban đầu được thay thế theo DEC-031.
- **Hiện tại** DEC-031 chuyển `JwtPrincipalService` sang `common` trong package `com.doan1.security`. `current()` gọi `authenticate()` và trả `Principal(accountId, fullName, role)`. `RequiresRoleInterceptor` xử lý `@RequiresRole` ở lớp hoặc phương thức. Service sở hữu dữ liệu kiểm tra quyền trên từng tài nguyên.
- **Lý do:** 6 bản sao phân kỳ (khác nhau về số trường `Principal`, có/không có `requireRole()`, thông điệp lỗi khác nhau) tạo rủi ro security — vá lỗi ở một chỗ không lan tới chỗ khác. Gom vào shared library đảm bảo mọi service dùng cùng một logic xác thực JWT.
- **Thay đổi ban đầu** `security-common/pom.xml` nhận thêm `jjwt` và `spring-boot-starter-web`; 8 controller được cập nhật import; 6 thư mục `security/` cục bộ đã xóa.

## DEC-018 — Loại bỏ hoàn toàn marketplace-service

- **Trạng thái:** Đã triển khai xóa (2026-11-21).
- **Quyết định:** Người dùng chọn bắt đầu lại dữ liệu từ đầu, không cần migrate legacy data. `marketplace-service` được xóa hoàn toàn khỏi repository:
  1. Xóa `LegacyProfileMigrationClient` khỏi `profile-service`.
  2. Xóa cấu hình `services.marketplace.url` khỏi `profile-service` và `api-gateway`.
  3. Dọn `GatewayRoutes.java`: xóa tham số không dùng và đổi tên route `"marketplace"` thành `"review"`.
  4. Xóa `marketplace-service` khỏi `back-end/pom.xml`.
  5. Xóa service `marketplace-service` và toàn bộ biến môi trường liên quan khỏi `docker-compose.yml`.
  6. Xóa schema `doan1_marketplace` khỏi `docker/mysql/init/001-create-schemas.sql`.
  7. Xóa toàn bộ thư mục `back-end/marketplace-service/`.
- **Lý do:** Profile, Catalog và Review đã bao phủ toàn bộ domain; giữ lại service legacy chỉ gây phân tán source of truth và lãng phí tài nguyên runtime (port 8082, container, schema). Bỏ hẳn giúp kiến trúc trong sạch, rõ ràng.

## DEC-019 — Loại bỏ hoàn toàn payment-service

- **Trạng thái:** Đã triển khai xóa (2026-11-21).
- **Quyết định:** Loại bỏ hoàn toàn `payment-service` khỏi repository và docker stack:
  1. Xóa `payment-service` khỏi `back-end/pom.xml`.
  2. Xóa cấu hình route `/api/payments/**` và `paymentUrl` khỏi `api-gateway` (`GatewayRoutes.java` và `application.yml`).
  3. Xóa service `payment-service` khỏi `docker-compose.yml`.
  4. Xóa thư mục `back-end/payment-service/`.
- **Lý do:** Payment lifecycle chưa có logic nghiệp vụ thật (chỉ có adapter skeleton) và chưa có nhu cầu sử dụng thực tế trong đồ án. Bỏ hẳn giúp hệ thống tập trung hoàn toàn vào core business: Identity, Profile, Catalog, Booking, Review và Notification. Khi nào triển khai cổng thanh toán thực sẽ thiết kế lại trực tiếp theo provider cụ thể.

## DEC-020 — Admin logout giữ tài khoản

- **Trạng thái:** Đã xác nhận (2026-11-30); thay thế hành vi DEC-016.
- **Quyết định:** Logout bằng refresh token hợp lệ của Admin thu hồi mọi refresh session thuộc account đó, nhưng giữ account. Logout CUSTOMER/PROVIDER tiếp tục thu hồi token family hiện tại.
- **Lý do:** Tránh xóa danh tính/quyền quản trị chỉ vì người dùng đăng xuất; hành vi này khớp source và regression tests hiện tại.

## DEC-021 — Danh mục provider được duyệt độc lập

- **Trạng thái:** Đã xác nhận và triển khai.
- **Quyết định:** Catalog là source of truth cho danh mục; provider có thể đăng ký không giới hạn category. Mỗi association có trạng thái `PENDING`, `APPROVED` hoặc `REJECTED`, lý do từ chối và thông tin reviewer. Category ban đầu được tạo khi nộp hồ sơ và được duyệt cùng hồ sơ; category đăng ký thêm phải chờ Admin duyệt riêng. Hồ sơ và category `APPROVED` hiện có tiếp tục hiển thị trong lúc category mới chờ duyệt.
- **Quy tắc:** Category `PENDING`/`REJECTED` không được dùng trong public provider lookup hoặc tạo package. Provider được rút yêu cầu `PENDING`; có thể gửi lại category `REJECTED`. Category Catalog bị tắt bị ẩn khỏi public và không dùng cho package/booking mới nhưng không đổi trạng thái duyệt của provider.
- **Tích hợp** Profile xác minh danh mục qua API nội bộ của Catalog và từ chối nếu không xác minh được. Khi duyệt hồ sơ, Admin duyệt cùng lúc mọi danh mục `PENDING` trên hồ sơ đó. Chỉ có nhật ký và sự kiện cấp hồ sơ. Khi xử lý yêu cầu theo từng danh mục, Profile ghi nhật ký và outbox riêng cho quyết định đó.
- **Lý do:** Danh mục là dữ liệu vận hành, không nên cần thay đổi code/migration cho từng loại hình; duyệt từng association tránh làm gián đoạn dịch vụ đã được chấp thuận.

## DEC-022 — Backup Service là operational service

- **Trạng thái.** Full Backup và lưu binlog đã được kiểm tra ngày 2026-12-09. Ngày 2026-12-27 đã kiểm tra PITR Java độc lập bằng dump và binlog MySQL thật với dữ liệu mẫu qua kho HTTPS mô phỏng S3. Đợt thử này chưa kiểm tra Cloudflare R2 thật, luồng PITR qua Admin hoặc việc khôi phục về MySQL chính. Ngày 28/12 đã thử Full và PITR qua Admin trên kho mô phỏng. Xem [biên bản bàn giao](./BACKUP_HANDOVER.md#kiểm-thử-thủ-công-ngày-28122026) để biết các ca chưa đạt.
- **Quyết định:** Thay Python backup worker bằng Java Spring Boot `backup-service`; giữ nguyên API Admin, định dạng status/audit và tên volume local để chuyển đổi không mất trạng thái. Gateway tiếp tục xác thực JWT/role ADMIN và service cũng xác minh role.
- **Ranh giới** Backup không sở hữu schema nghiệp vụ. Tài khoản sao lưu có quyền đọc sáu schema và các [quyền vận hành MySQL](../docker/mysql/init/002-create-backup-user.sh) phục vụ dump và lưu binlog, gồm `RELOAD` để đóng file log. Full Restore và PITR chỉ nạp dữ liệu vào MySQL phục hồi theo DEC-027.
- **Rollback:** Khôi phục phiên bản triển khai trước đó hoặc build lại service từ Git; giữ nguyên volume `backup-worker-state` và R2 object format. Không xóa database/recovery volumes trong quá trình chuyển đổi.

## DEC-023 — Tách mã dùng chung backend theo trách nhiệm

- **Trạng thái** DEC-031 thay thế cách chia module Maven. Ranh giới trách nhiệm vẫn áp dụng.
- **Quyết định ban đầu** Tách năm module theo trách nhiệm. DEC-031 đã gộp chúng vào `common`. Hợp đồng sự kiện, HTTP client, tiện ích API, outbox và bảo mật vẫn tách theo package.
- **Ranh giới:** Module chung không sở hữu dữ liệu nghiệp vụ hoặc truy cập schema của dịch vụ. Profile và Notification giữ wrapper `IdentityAccountClient` riêng vì cách chuyển lỗi HTTP thành lỗi nghiệp vụ khác nhau; transport và timeout dùng chung.
- **Tương thích:** Event DTO và generic pagination được dùng chung ở producer/consumer hoặc API phù hợp. Mọi thay đổi cần giữ nguyên JSON/API contract và được xác minh ở các consumer/caller liên quan.
- **Lý do:** Gom phần logic lặp có cùng invariant nhưng không xóa khác biệt thuộc service owner; giới hạn module theo trách nhiệm giúp tránh một thư viện chung chứa domain logic.

## DEC-024 — Tài khoản MySQL riêng theo schema sở hữu

- **Trạng thái:** Đã triển khai; kiểm tra runtime xác nhận cho Identity, chưa xác minh toàn bộ user hoặc nâng cấp volume hiện hữu.
- **Quyết định:** Một MySQL server chứa nhiều schema; mỗi domain service dùng DB username riêng, chỉ được cấp quyền trên schema do service đó sở hữu. `ALL PRIVILEGES` trong schema riêng cho phép Flyway quản lý DDL; không có truy vấn chéo schema giữa domain services. Backend CI kiểm tra tham chiếu trực tiếp tới schema khác bằng `scripts/check-no-cross-schema.sh`.
- **Ngoại lệ vận hành:** `backup-service` dùng credential riêng có quyền đọc nhiều schema và archive binlog để thực hiện backup/PITR; đây không phải quyền truy vấn domain và vẫn là ngoại lệ cần lưu ý.
- **Lý do:** Giảm phạm vi ảnh hưởng khi thông tin đăng nhập một service bị lộ, trong khi giữ chung MySQL server cho stack local.

## DEC-025 — Chỉ bật OpenAPI trong profile development

- **Trạng thái:** Đã cấu hình; runtime kiểm chứng 200/404 hiện chỉ được thực hiện cho Catalog.
- **Quyết định:** Service OpenAPI JSON và Swagger UI chỉ được bật trong profile `dev`, không phải public API. Gateway vẫn là entry point cho client; port service trên host chỉ dùng debug local và bind loopback. `backup-service` port 8090 không publish ra host trong Compose.
- **Lý do:** Cung cấp contract machine-readable cho phát triển mà không mở giao diện tài liệu trong production hoặc biến service port thành public entry point.
- **Xác minh:** Cấu hình profile tồn tại ở các API services; chưa có bằng chứng runtime production-profile cho tất cả service.

## DEC-026 — Dùng chung bộ kiểm tra service API key

- **Trạng thái:** Đã triển khai; unit test bao phủ key đúng, sai, thiếu/rỗng và kiểm tra ngưỡng cấu hình.
- **Quyết định:** Các endpoint nhận `X-Service-Api-Key` dùng `ServiceApiKeyValidator` trong `common` theo DEC-031. Bộ kiểm tra dùng `MessageDigest.isEqual` trên byte UTF-8. Giữ nguyên status lỗi và ngưỡng tối thiểu sẵn có của từng endpoint.
- **Giới hạn:** API key tĩnh không xác định danh tính/ủy quyền riêng theo service và chưa có rotation tự động. Khi xoay key, cập nhật `.env` ở cả phía gọi và nhận rồi recreate/restart các service liên quan. Hướng nâng cấp là JWT service riêng hoặc mTLS.
- **Lý do:** Loại bỏ các bản so sánh lặp nhưng giữ nguyên contract lỗi và hành vi hiện tại của từng API nội bộ.

## DEC-027 — Không restore trực tiếp vào MySQL chính

- **Trạng thái** Đang áp dụng. Đã gỡ chức năng khôi phục trực tiếp lên MySQL chính.
- **Quyết định** Hỗ trợ Full Backup, lưu binlog, khôi phục toàn phần và PITR trên MySQL phục hồi độc lập. Không cung cấp API, tài khoản, UI hoặc cấu hình thay schema trực tiếp trên MySQL chính.
- **Lý do:** `DROP DATABASE` và thay toàn bộ schema trên primary yêu cầu cơ chế dừng ghi thật, rollback bền vững và diễn tập vận hành chưa được hệ thống bảo đảm. Giữ recovery instance làm vùng phục hồi an toàn tách khỏi primary.
- **Hệ quả:** Operator có thể xác minh dữ liệu trên recovery, nhưng cần quy trình riêng có xác nhận và sao lưu thay thế nếu sau này muốn gắn dữ liệu vào primary.
