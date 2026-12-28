# Quyết định và đề xuất kiến trúc

## DEC-034 — WebSocket cho trạng thái tác vụ và nhật ký Admin Backup

- **Trạng thái** Người phụ trách đã duyệt DEC-034 và kết quả giai đoạn 1, sau đó cho phép triển khai giai đoạn 2 ngày 2026-12-29.
- **Lý do** Trước đây trang `/admin/backups` đọc nhật ký mỗi 5 giây và hỏi trạng thái tác vụ theo lịch riêng. Hai vòng polling tạo yêu cầu ngay cả khi không có thay đổi và khiến Admin phải chờ lần đọc tiếp theo mới thấy kết quả.
- **Quyết định** Giữ các API REST cho tải ban đầu, thao tác, làm mới thủ công và tải lại dữ liệu khi tác vụ kết thúc. Thay cả hai vòng polling bằng [WebSocket](./BACKUP_RECOVERY.md#khung-nhật-ký) tại `/api/admin/backups/ws`. Khi mất kết nối, giữ dữ liệu đã hiển thị, báo mất kết nối, không báo sẵn sàng và cho phép làm mới thủ công. Tự kết nối lại với thời gian chờ tăng dần, không có polling dự phòng.
- **Đồng bộ** Mỗi lần kết nối, kể cả kết nối lại, `backup-service` gửi snapshot gồm trạng thái tác vụ, tối đa 500 dòng trong bộ nhớ và `lastSeq`. Sau đó, nơi lưu trạng thái và `BackupLogBuffer` phát thay đổi ngay khi ghi. Client đối chiếu tác vụ theo `jobId` của phản hồi `202` và gộp log theo `seq`, cập nhật tại chỗ khi buffer gộp dòng lặp. Với `resume`, server gửi phần còn thiếu sau `lastSeq` hoặc trả `reset` để client lấy snapshot mới nếu mốc đã bị loại khỏi buffer. Nhật ký vẫn mất khi service khởi động lại.
- **Phương án đã cân nhắc** Giữ polling giúp tránh thay đổi proxy nhưng vẫn có độ trễ và các lượt đọc rỗng. SSE hỗ trợ đẩy sự kiện một chiều và tiếp tục qua `Last-Event-ID` khi kết nối lại. WebSocket cho phép client gửi `resume` ngay trên kết nối đang mở.
- **Rủi ro xác thực** Trình duyệt tự gửi cookie nên cần kiểm tra `Origin` khi bắt tay để ngăn trang khác dùng phiên Admin. Gateway và `backup-service` đều phải xác minh JWT và quyền `ADMIN` theo DEC-005 và DEC-022. Ưu tiên `Authorization`. Chỉ khi thiếu header trên đúng đường dẫn bắt tay mới đọc cookie HttpOnly `nhatot_session`. Không truyền token qua URL.
- **Rủi ro vận hành** nginx có thể làm hỏng bước nâng cấp kết nối hoặc ngắt phiên nhàn rỗi. Location riêng chuyển tiếp `Upgrade` và `Connection` qua HTTP/1.1, với thời gian chờ đọc 1 giờ và heartbeat mỗi 25 giây. Route HTTP `backup` đã chuyển tiếp thành công WebSocket qua Gateway. Giới hạn khung nhận từ upstream là 2 MiB để chứa snapshot 500 dòng.
- **Giai đoạn 2** Thanh điều hướng Admin dùng chung WebSocket với trang Backup. Booking ghi sự kiện vào outbox khi lịch vào hoặc rời `PENDING_ADMIN_REVIEW`. [Notification](./services/notification/README.md#số-việc-chờ-admin) ghi thông báo mới vào inbox chung của vai trò `ADMIN` và phát số việc đang chờ thuộc bốn nhóm. Inbox lưu cả lịch sử đã xử lý nên đếm số thông báo sẽ sai.
- **Nguồn số liệu** Khi mở luồng hoặc nhận sự kiện, Notification dùng JWT Admin của phiên để đọc tổng từ API của Profile, Catalog và Booking. Mỗi dịch vụ chỉ đọc dữ liệu của mình. Số danh mục xin thêm chỉ tính yêu cầu trên hồ sơ đã duyệt để tránh đếm hai lần hồ sơ mới. Gửi số tuyệt đối giúp đồng bộ cả việc tồn trước khi triển khai và tránh cộng trùng khi sự kiện được giao lại.
- **Giới hạn** Mỗi phiên mở một luồng HTTP nội bộ tới Notification. Điểm phát tín hiệu hiện ở bộ nhớ của một instance Notification như cấu hình Compose. Muốn chạy nhiều instance cần phân phối tín hiệu tới tất cả instance có phiên đang mở. Lỗi nguồn số liệu chỉ làm cũ bộ đếm, nhật ký và trạng thái Backup vẫn hoạt động.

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
- **Quyết định:** `R2_RESTORE_*` là cặp tùy chọn; khi thiếu, `backup-service` dùng khóa R2 chính cho thao tác đọc. Compose không bắt buộc cặp khóa này. PITR và diễn tập chỉ dựng dữ liệu trong `mysql-recovery`; restore lên MySQL chính chỉ chạy bằng runbook thủ công sau khi dừng toàn bộ writer.
- **Lý do:** Duy trì fallback hợp lý cho triển khai nhỏ nhưng tách khóa read-only là lựa chọn bảo mật khuyến nghị; chặn restore ghi đè tự động khỏi API Admin.

## DEC-031: Gộp các module chung thành `common` và tối ưu chất lượng backend (2026-12-16)
- **Trạng thái:** Đã triển khai và xác minh.
- **Quyết định:** Gộp 5 module chung cũ (`events-common`, `common-client`, `api-common`, `outbox-common`, `security-common`) thành một module `common` duy nhất với các dependency tùy chọn (`<optional>true</optional>`). Áp dụng `GlobalCommonExceptionHandler` chuẩn hóa lỗi trả về với trường `code` (enum `ErrorCode`), tích hợp `PaginationUtils` chuẩn hóa phân trang [1, 100], và kiểm quyền quản trị/provider tự động qua annotation `@RequiresRole`.
- **Lý do:** Giảm độ phức tạp của Maven reactor, tối ưu thời gian build và Docker context, đồng thời đảm bảo tính nhất quán về kiểm quyền và xử lý ngoại lệ trên toàn bộ hệ thống backend.

## DEC-001 — Không tạo Admin service theo mặc định

- **Trạng thái:** Đã xác nhận.
- **Quyết định:** Admin là role/portal; thao tác thuộc domain service sở hữu dữ liệu. Không tạo service CRUD tổng hợp hoặc cho service truy cập database service khác.
- **Lý do:** Giữ ownership nhất quán, giảm deployables và không phân chia chỉ theo role.

## DEC-002 — Bốn business services ban đầu

- **Trạng thái:** Baseline ban đầu; được mở rộng bởi DEC-011 và DEC-012.
- **Quyết định:** Identity & Access, Marketplace, Booking, Payment; API Gateway là edge component.
- **Lý do:** Giữ domain boundaries rõ; Payment cần hỗ trợ nhiều payment providers. Profile, Catalog và Notification được thêm sau theo các quyết định mới.

## DEC-003 — Không thêm broker/cache trước use case

- **Trạng thái:** Superseded một phần bởi DEC-012.
- **Quyết định:** Bắt đầu giao tiếp đồng bộ; chưa thêm Kafka/RabbitMQ/Redis.
- **Lý do ban đầu:** Chưa có throughput/asynchronous workflow requirement cụ thể. RabbitMQ hiện chỉ được thêm cho package notification/outbox; không có cache.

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
- **Còn mở:** Edit/delete. Admin moderation đã được triển khai theo yêu cầu bổ sung; ownership đã được chốt tại DEC-008.

## DEC-007 — Slot overlap và booking lặp

- **Trạng thái:** Đã xác nhận; hold booking thứ hai được người dùng chốt ngày 2026-11-30.
- **Quyết định:** Provider chỉ bận ở slot bị trùng. Mỗi khách tối đa hai booking đang mở trong cùng category. Booking mở thứ hai chuyển `PENDING_ADMIN_REVIEW`, giữ chỗ và quota đến khi Admin approve (chuyển `REQUESTED`) hoặc reject (`REJECTED`); lần thứ ba bị chặn. `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED` là open statuses; `REJECTED`, `CANCELLED`, `COMPLETED` giải phóng quota. Các request tạo đồng thời phải serialize quota theo customer/category và slot theo provider.
- **Còn mở:** Slot timezone/boundaries; complaint workflow và dữ liệu/ngữ cảnh Admin được xem. Hiện chưa có complaint service; Admin review dùng thông tin booking hiện có.

## DEC-008 — Review là service riêng, eligibility thuộc Booking

- **Trạng thái:** Đã triển khai ở mức API, database riêng và event outbox.
- **Quyết định:** Review service lưu review; Booking xác minh booking đã `COMPLETED`, reviewer là participant và trả target ID/role qua API nội bộ. Review ghi `ReviewSubmitted` vào outbox; Profile cập nhật rating projection idempotent khi nhận event.
- **Lý do:** Review có vòng đời và lưu lượng thay đổi riêng; Profile sở hữu rating projection, Booking sở hữu trạng thái/participant. Không chia sẻ database hoặc entity.

## DEC-009 — Provider sửa hồ sơ phải được duyệt lại

- **Trạng thái:** Đã xác nhận.
- **Quyết định:** Provider chỉ cập nhật profile gắn với account của chính mình. Mỗi lần cập nhật đưa profile về `PENDING`; toàn bộ profile bị ẩn khỏi truy vấn public cho tới khi Admin duyệt lại.
- **Lý do:** Không để nội dung mới chưa kiểm duyệt hiển thị và cũng không tiếp tục hiển thị nội dung cũ sau khi provider đã gửi chỉnh sửa.
- **Ngoại lệ:** Đăng ký thêm category là yêu cầu kiểm duyệt riêng theo DEC-021; không cập nhật nội dung profile và không làm ẩn category đã duyệt.

## DEC-010 — Provider packages cần Admin duyệt

- **Trạng thái** Đã xác nhận. Ngày 2026-12-28 chốt cách lưu trữ khi xóa gói trong Catalog.
- **Phạm vi giai đoạn 8** Chủ sở hữu có vai trò PROVIDER và đúng phiên bản được lưu trữ gói `DRAFT` hoặc `REJECTED`. Không xóa vật lý. Giữ nội dung và trạng thái trước khi lưu trữ, ghi `archived_at`, tăng phiên bản và ghi hành động `DELETED` cùng tài khoản thực hiện trong một giao dịch. Không sử dụng `INACTIVE` cho thao tác này.
- **Quyền truy cập** Gói đã lưu trữ không xuất hiện trong danh sách, tìm kiếm, chi tiết hoặc API lấy gói cho Booking. Chỉ ADMIN được tra lịch sử theo mã gói, kể cả với bản ghi `DELETED` còn lại sau khi xóa cứng ở phiên bản cũ. Không tự dựng lại gói, không sửa lịch hẹn cũ. Quyết định chỉ áp dụng cho gói dịch vụ của Catalog.
- **Quyết định:** Provider tạo/sửa/archive gói dịch vụ; giá là VND nguyên số, phone theo gói được hiển thị sau duyệt; sửa gói APPROVED đưa về `PENDING_APPROVAL`; xóa là archive. Admin moderation thuộc Catalog.
- **Ranh giới:** Catalog sở hữu package, category, giá và moderation; Profile sở hữu provider profile. Booking liên kết package và lưu price snapshot theo DEC-015.
- **Implementation note:** Workflow, API và migration có trong `catalog-service`; xem [Catalog service docs](./services/catalog/README.md) và [development status](./DEVELOPMENT_STATUS.md).

## DEC-011 — Profile sở hữu customer/provider profile và rating projection

- **Trạng thái:** Đã xác nhận và triển khai.
- **Quyết định:** Profile sở hữu hồ sơ khách hàng, hồ sơ provider, trạng thái duyệt/suspension và rating projection. Dữ liệu legacy được import qua API nội bộ, không truy cập DB xuyên service. `ReviewSubmitted` được chiếu idempotent theo review ID.

## DEC-012 — Domain events qua transactional outbox

- **Trạng thái:** Đã triển khai cho Catalog, Booking và Review; Payment hoãn.
- **Quyết định:** Service lưu event trong cùng transaction với thay đổi nghiệp vụ; publisher gửi durable message tới RabbitMQ và đánh dấu published sau publisher confirm. Notification/Profile xử lý event idempotent.
- **Phạm vi:** Catalog phát package lifecycle events; Booking phát `BookingCompleted`; Review phát `ReviewSubmitted`. Payment lifecycle/event và Payment saga chưa triển khai theo phạm vi đã chốt.

## DEC-013 — Flyway migration có baseline

- **Trạng thái:** Đã triển khai cho Identity, Profile, Catalog, Marketplace, Booking, Review và Notification.
- **Quyết định:** Mỗi service sở hữu migration và schema riêng, Hibernate `validate`. Marketplace/Booking dùng baseline cho database đã có dữ liệu và migration versioned cho thay đổi tiếp theo.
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

- **Trạng thái:** Đã triển khai (2026-11-21).
- **Quyết định:** Một class `JwtPrincipalService` duy nhất nằm trong module `security-common` (`com.doan1.security`); không có bản sao cục bộ tại từng service. `Principal` record có ba trường: `accountId`, `fullName`, `role`. Cả hai method `authenticate()` và `requireRole()` đều được cung cấp sẵn.
- **Lý do:** 6 bản sao phân kỳ (khác nhau về số trường `Principal`, có/không có `requireRole()`, thông điệp lỗi khác nhau) tạo rủi ro security — vá lỗi ở một chỗ không lan tới chỗ khác. Gom vào shared library đảm bảo mọi service dùng cùng một logic xác thực JWT.
- **Phạm vi ảnh hưởng:** `security-common/pom.xml` nhận thêm `jjwt` và `spring-boot-starter-web`; 8 controller được cập nhật import; 6 thư mục `security/` cục bộ đã xóa.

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
- **Tích hợp:** Profile xác minh từng category với Catalog qua API nội bộ có service key và fail closed. Category decisions ghi audit và Profile outbox trong cùng transaction; Notification xử lý event idempotently.
- **Lý do:** Danh mục là dữ liệu vận hành, không nên cần thay đổi code/migration cho từng loại hình; duyệt từng association tránh làm gián đoạn dịch vụ đã được chấp thuận.

## DEC-022 — Backup Service là operational service

- **Trạng thái.** Full Backup và lưu binlog đã được kiểm tra ngày 2026-12-09. Ngày 2026-12-27 đã kiểm tra PITR Java độc lập bằng dump và binlog MySQL thật với dữ liệu mẫu qua kho HTTPS mô phỏng S3. Đợt thử này chưa kiểm tra Cloudflare R2 thật, luồng PITR qua Admin hoặc việc khôi phục về MySQL chính.
- **Quyết định:** Thay Python backup worker bằng Java Spring Boot `backup-service`; giữ nguyên API Admin, định dạng status/audit và tên volume local để chuyển đổi không mất trạng thái. Gateway tiếp tục xác thực JWT/role ADMIN và service cũng xác minh role.
- **Ranh giới:** Đây là hạ tầng vận hành, không phải domain service và không sở hữu schema nghiệp vụ. Service dùng tài khoản backup chỉ-đọc để dump/archive. PITR luôn dựng ở recovery trước; thao tác khôi phục schema chính riêng, có xác nhận và dùng credential vận hành khác theo DEC-027. Có thể flush binary log trên MySQL chính để đóng file cần archive.
- **Rollback:** Khôi phục phiên bản triển khai trước đó hoặc build lại service từ Git; giữ nguyên volume `backup-worker-state` và R2 object format. Không xóa database/recovery volumes trong quá trình chuyển đổi.

## DEC-023 — Tách mã dùng chung backend theo trách nhiệm

- **Trạng thái:** Đã triển khai.
- **Quyết định:** Maven reactor duy trì các module dùng chung tách theo vai trò: `events-common` cho event contracts, `common-client` cho REST transport tới Identity, `api-common` cho `PageResponse<T>`, `outbox-common` cho outbox/RabbitMQ publisher và `security-common` cho JWT helpers.
- **Ranh giới:** Service chỉ phụ thuộc module cần thiết; module dùng chung không sở hữu domain data hoặc truy cập schema service. Profile và Notification giữ wrapper `IdentityAccountClient` riêng vì cách chuyển lỗi HTTP thành lỗi nghiệp vụ khác nhau; transport và timeout dùng chung.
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
- **Quyết định:** Các endpoint nhận `X-Service-Api-Key` dùng `ServiceApiKeyValidator` trong `security-common`; so sánh dùng `MessageDigest.isEqual` trên byte UTF-8. Giữ nguyên status lỗi và ngưỡng tối thiểu sẵn có của từng endpoint.
- **Giới hạn:** API key tĩnh không xác định danh tính/ủy quyền riêng theo service và chưa có rotation tự động. Khi xoay key, cập nhật `.env` ở cả phía gọi và nhận rồi recreate/restart các service liên quan. Hướng nâng cấp là JWT service riêng hoặc mTLS.
- **Lý do:** Loại bỏ các bản so sánh lặp nhưng giữ nguyên contract lỗi và hành vi hiện tại của từng API nội bộ.

## DEC-027 — Không restore trực tiếp vào MySQL chính

- **Trạng thái:** Quyết định đã gỡ implementation.
- **Quyết định:** Hệ thống chỉ hỗ trợ Full Backup/Binlog archive và PITR restore sang MySQL recovery độc lập. Không cung cấp API, tài khoản, UI hoặc cấu hình thay schema trực tiếp trên MySQL chính.
- **Lý do:** `DROP DATABASE` và thay toàn bộ schema trên primary yêu cầu cơ chế dừng ghi thật, rollback bền vững và diễn tập vận hành chưa được hệ thống bảo đảm. Giữ recovery instance làm vùng phục hồi an toàn tách khỏi primary.
- **Hệ quả:** Operator có thể xác minh dữ liệu trên recovery, nhưng cần quy trình riêng có xác nhận và sao lưu thay thế nếu sau này muốn gắn dữ liệu vào primary.
