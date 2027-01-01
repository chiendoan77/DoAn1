# Changelog

## 2027-01-01 — Cấu trúc thư mục frontend

- Nhóm trang công khai, xác thực và cá nhân theo quy ước App Router. Giữ nguyên URL của 19 trang và 3 Route Handler.
- Tách mã trình duyệt và máy chủ trong `src/lib/`, đưa CSS và phông chữ toàn ứng dụng vào `src/app/_styles/`. [Sơ đồ thư mục](../front-end/README.md#cấu-trúc-thư-mục) chỉ rõ vị trí các màn hình và thành phần dùng chung.
- Đặt kiểm thử quản trị cạnh từng màn hình, tách kiểm thử lịch hẹn khỏi tài khoản và cập nhật đường dẫn trong [sổ kiểm thử](./TEST_CASES.csv).

## 2026-12-30 — Pact và khôi phục từ Cloudflare R2

- Bổ sung profile `pact` để kiểm tra ba tương tác Booking gọi Catalog, mỗi tương tác có kiểm thử consumer và provider. [MAN-008](./VERIFICATION_53_2026-12-30.html#MAN-008) đạt.
- Xác nhận [BKP-003 và BKP-005](./BACKUP_HANDOVER.md) trên R2 thật bằng dữ liệu mẫu trong hai MySQL cách ly. Đối chiếu giao dịch trước và sau mốc PITR cho cả sáu schema.
- Giữ mã `RECOVERY_NOT_AVAILABLE` trong trạng thái khi recovery không sẵn sàng. Không trả nội dung lỗi nội bộ. [Sổ kiểm thử](./TEST_CASES.csv) đạt 213/213.

## 2026-12-30 — Xác minh 53 ca còn lại

- Profile kiểm tra cấu trúc URL ảnh đại diện của khách hàng. Bổ sung bốn ca dữ liệu sai và sáu ca xác nhận gửi sự kiện của Booking và Review.
- Sửa chuyển hướng sau xác minh phiên ở gốc khu vực Admin và Provider. Bổ sung ba ca hồi quy và kiểm tra lại trên Chromium.
- Lượt đầu xác nhận 50/53 ca, gồm 5 ca giao diện đối chiếu theo tiêu chí đã cập nhật. Lượt bổ sung cùng ngày xác nhận ba ca còn lại.

## 2026-12-30 — Quyền tệp Backup, so sánh recovery và điện thoại nhà cung cấp

- [BKP-002](./BACKUP_HANDOVER.md#kiểm-tra-lại-ngày-30122026) sửa quyền các tệp trạng thái cụ thể khi worker khởi động, giữ nguyên dữ liệu và khóa điều tra.
- [BKP-037](./BACKUP_HANDOVER.md#kiểm-tra-lại-ngày-30122026) xóa kết quả so sánh cũ khi Admin khởi chạy Full Restore hoặc PITR và khi phát hiện thay đổi từ phiên khác.
- [WEB-21](./WEB_VERIFICATION_2026-12-29.html#phone-retest) sửa biểu thức kiểm tra số điện thoại trên biểu mẫu hồ sơ nhà cung cấp. Bổ sung kiểm thử hồi quy và cập nhật [sổ kiểm thử](./TEST_CASES.csv).

## 2026-12-29 — Đối chiếu tài liệu với backend và kiểm thử web

- Đồng bộ [quyết định](./DECISIONS.md), quy tắc đặt lịch, quyền đọc và sửa đánh giá, luồng sự kiện, cấu hình Flyway và khóa dịch vụ với mã nguồn `72dee6f`. Chính sách múi giờ và biên khung giờ vẫn mở.
- BFF giữ nguyên 204 khi lưu trữ gói. Biểu mẫu đặt lịch đóng hộp xác nhận và đưa tiêu điểm tới lỗi khi yêu cầu bị từ chối. Lịch sử cho phép tác giả sửa đánh giá đang hiển thị.
- Catalog bổ sung `providerAccountId` vào `PackageEvent`. Notification dùng mã này để gửi kết quả kiểm duyệt gói đến đúng tài khoản. Chưa chuyển lại thông báo cũ.
- [Lượt kiểm tra trước khi sửa WEB-06](./WEB_VERIFICATION_2026-12-29.html#previous-run) ghi nhận 25 ca đạt ngay, [WEB-06](./WEB_VERIFICATION_2026-12-29.html#prev-web-06) đạt khi thử lại. Cả 4 ca web từng lỗi ở lượt đầu đều đạt.
- [Sửa WEB-06](./WEB_VERIFICATION_2026-12-29.html#diagnosis) bằng cách cập nhật riêng từng trường và dùng chung mã danh mục cho ô chọn và yêu cầu lưu. Khi sửa gói có danh mục không còn hợp lệ, người dùng phải chọn lại. Bổ sung 4 kiểm thử hồi quy. Tái hiện được HTTP 400 trên bản cũ, sau sửa cả 24 lần thử khi đang tải đều trả 201.
- [Lượt kiểm chứng sau sửa WEB-06](./WEB_VERIFICATION_2026-12-29.html#current) đạt 22/22 ca web và 4/4 ca Gateway với dữ liệu mới. Biên bản bổ sung 83 ảnh của lượt này và 3 ảnh chẩn đoán, kèm đối chiếu Booking, Notification, Review và Mailpit.

## 2026-12-29 — Điều hướng theo vai trò

- Khi mở lại trang chủ với phiên còn hiệu lực, Admin vào trang quản trị và Provider vào trang quản lý gói dịch vụ. Khách hàng và khách chưa đăng nhập vẫn ở trang chủ.
- Đăng nhập dùng cùng trang mặc định theo vai trò và giữ đường dẫn nội bộ `next` hợp lệ.

## 2026-12-28 — Dùng chung kho ảnh hồ sơ

- Customer và Provider dùng một cấu hình bucket và URL công khai. Giữ đường dẫn cũ theo vai trò. Backup chặn ghi trùng kho ảnh. Màn hình PITR ghi rõ cách khôi phục tệp ảnh riêng.

## 2026-12-28 — Chuẩn hóa Docker Compose

- Giữ một Compose ứng dụng ở gốc và chuyển cấu hình CLI khôi phục độc lập vào `docker/recovery/`. Khi chạy lại lệnh cũ, cập nhật đường dẫn theo [hướng dẫn khôi phục](./BACKUP_RECOVERY.md).
- Dùng chung bước build Maven trong `back-end/Dockerfile`. Backup và CLI chọn target `backup`. CI kiểm tra cấu hình ứng dụng, CHECK, FULL_ONLY và PITR.

## 2026-12-28 — Sửa thông báo danh mục và điểm đánh giá, tách trách nhiệm backend

- Notification V3 tăng độ dài `related_type`. Kênh tùy chọn chỉ gửi sau khi commit inbox.
- Profile V10 lưu trạng thái ẩn và mốc sự kiện đánh giá. Review dùng thời điểm sửa trong `ReviewSubmitted` khi cập nhật. Xem [hướng dẫn đối soát](./services/profile/README.md#sự-kiện) cho dữ liệu đã có.
- Tách truy vấn, ghi outbox, quản trị tài khoản và hồ sơ, khôi phục mật khẩu, lập lịch và đọc metadata backup. Booking lấy dữ liệu từ xa trước khi giữ khóa. Giữ nguyên các route và DTO công khai.
- Bổ sung kiểm thử phụ thuộc theo [DEC-033](./DECISIONS.md#dec-033--phân-tách-nghiệp-vụ-và-giao-tiếp-http-trong-backend). Chuyển `JwtTestKeys` sang test JAR nội bộ.
- Bổ sung [bộ kiểm thử tích hợp Docker](../scripts/test-rating-integration.py) cho hai migration, đối soát rating và phát lại sự kiện qua RabbitMQ. Đã kiểm tra bằng dữ liệu mẫu trên mạng nội bộ riêng và xác nhận dọn tài nguyên qua log.

## 2026-12-28 — Đối chiếu tài liệu và kiểm thử thủ công

- Ghi kết quả [kiểm thử Admin, PITR, Compare, nâng cấp Catalog và Mailpit](./BACKUP_HANDOVER.md#kiểm-thử-thủ-công-ngày-28122026) vào [sổ kiểm thử](./TEST_CASES.csv). Tách kết quả kho mô phỏng khỏi các ca yêu cầu Cloudflare R2.
- Bổ sung các API danh sách và tạo Full còn thiếu. Ghi nhận lỗi quyền tệp cũ và kết quả Compare không cập nhật sau diễn tập. Chưa thay đổi mã xử lý hai lỗi.

## 2026-12-28 — Nghiệm thu và bàn giao backup (giai đoạn 9)

- Tách [hai quy trình phục hồi](./BACKUP_RECOVERY.md#chọn-quy-trình-theo-sự-cố), bổ sung ví dụ Restore và Compare, mốc thời gian, điều kiện dừng, quyền thực, cấu hình R2 và bằng chứng cần giữ.
- Thêm [bài thử PowerShell](./RECOVERY_DRILL.md#xuất-và-nạp-lại-bản-sao-bằng-powershell) cho sáu schema trên hai máy MySQL cô lập. Script 002 chuyển SQL chứa mật khẩu qua đầu vào chuẩn và giữ nguyên danh sách quyền.
- [Biên bản bàn giao](./BACKUP_HANDOVER.md) ghi kết quả DR-01 đến DR-13, bộ kiểm thử hồi quy và lịch đề xuất. Còn phải tách kho ảnh và khóa dùng chung, xác nhận quyền R2, kênh cảnh báo ngoài hệ thống và mục tiêu phục hồi trước khi vận hành thật.

## 2026-12-28 — Lưu trữ gói dịch vụ (giai đoạn 8)

- Catalog dùng Flyway V4 và lưu thời điểm lưu trữ thay cho xóa dòng. Ghi hành động `DELETED` cùng tài khoản và phiên bản trong một giao dịch. Giữ dữ liệu đặt lịch đã tạo.
- Nhà cung cấp chỉ thấy **Lưu trữ** trên gói nháp hoặc bị từ chối. Admin có thể [tra lịch sử theo mã](./services/catalog/README.md#lưu-trữ-gói-theo-dec-010) kể cả khi gói đã biến mất khỏi danh sách. Không tự phục hồi dữ liệu đã xóa.

## 2026-12-28 — Bảo vệ R2 và dữ liệu tạm (giai đoạn 7)

- Giới hạn phiên đọc S3, chặn ghi backup vào kho ảnh và cảnh báo cấu hình khóa phục hồi trên Admin. Giữ đường đọc bản cũ theo DEC-028.
- Cô lập file tạm, dọn phần sót sau gián đoạn theo khóa worker và tách khỏi lịch sử điều tra. Giới hạn thông tin lỗi đưa lên log, trạng thái và audit.
- Thử thay khóa, khóa theo prefix và mất trạng thái trên kho mô phỏng. Chưa thay đổi quyền, dữ liệu hay retention trên Cloudflare.

## 2026-12-28 — Giám sát backup và trạng thái tác vụ (giai đoạn 6)

- Micrometer xuất số liệu từ trạng thái cục bộ. Prometheus kiểm tra worker và 9 điều kiện cảnh báo trên mạng nội bộ. Bổ sung [quy trình xử lý](./runbooks/backup.md) và bài thử đích nhận giả lập, chưa gửi thông báo ra ngoài.
- Admin đối chiếu mã tác vụ sau HTTP 202, theo dõi lỗi và làm mới danh sách khi công việc kết thúc. Sau khi khởi động lại cần có lần quét thành công mới. Kết quả diễn tập thiếu bằng chứng giữ nguyên thời điểm thành công đã xác minh trước đó.

## 2026-12-27 — Theo dõi và bảo toàn binlog (giai đoạn 5)

- Worker kiểm tra nguồn MySQL, file trùng tên, SHA256 và khoảng thiếu. Dùng điều kiện ghi cho object mới và cập nhật manifest. [Hướng dẫn chuyển kho](./BACKUP_RECOVERY.md#cấu-hình-r2) nêu cách giữ kho cũ chỉ đọc khi thiếu định danh.
- [Admin](./API_DOCUMENTATION.md) hiển thị tuổi giao dịch chờ, tình trạng quét và mốc giao dịch đã xác minh. Chuẩn bị binlog là thao tác riêng có xác nhận, khóa và audit. Restore kiểm tra lại điểm dừng giao dịch trước khi thay dữ liệu recovery.
- Giữ nguyên lịch quét, lịch Full Backup và thời hạn binlog. Đã thử tình huống R2 gián đoạn, nguồn mới trùng tên và PITR với hai MySQL riêng. Xem BKP-015 đến BKP-017.

## 2026-12-27 — Kiểm chứng diễn tập Restore (giai đoạn 4)

- Full Backup mới lưu báo cáo có phiên bản ở `verification/`. Diễn tập đối chiếu danh mục, cấu trúc, Flyway, số dòng và nội dung với đúng bản sao. Kết quả thiếu bằng chứng được ghi `PARTIAL`.
- [API Admin](./API_DOCUMENTATION.md) yêu cầu xác nhận trước khi thay dữ liệu recovery. Tách mã tác vụ khỏi mã kết quả, lưu lịch sử và báo rõ bước lỗi. Giao diện phân biệt kết quả Full Restore với trạng thái chưa kiểm thử PITR.
- [Hai lượt diễn tập độc lập](./RECOVERY_DRILL.md) đo thời gian đến khi đọc, ghi thử và hoàn tác trên booking mẫu. Lượt đầy đủ đạt bảy ca DR. Xem BKP-012 đến BKP-014.

## 2026-12-27 — Phát hiện dữ liệu thiếu khi so sánh (giai đoạn 3)

- Compare đọc danh mục của cả hai MySQL, nhận diện schema hoặc bảng bị thiếu và kiểm tra cấu trúc trước khi đọc dòng. Thay `GROUP_CONCAT` bằng đối chiếu tuần tự theo từng thành phần khóa, tách NULL và chuỗi rỗng.
- [API Compare](./API_DOCUMENTATION.md) và giao diện Admin hiển thị phạm vi đã kiểm tra, lý do chưa hoàn tất và cảnh báo khi nguồn còn có thể ghi. Giới hạn xem trước độc lập với số dòng đã đọc. Khóa và nội dung nhạy cảm được che mặc định.
- [BKP-010 và BKP-011](./TEST_CASES.csv) bao gồm kiểm thử giới hạn, mất schema, khác biệt ở cuối dữ liệu, khóa nhị phân, mất kết nối và thời gian chờ.

## 2026-12-27 — Chặn ghi và thay MySQL (giai đoạn 2)

- Thay hướng dẫn nạp đè primary bằng [quy trình chuyển máy và quay lại](./BACKUP_RECOVERY.md). Bổ sung cách giữ chứng cứ, kiểm tra bản sao trên đích trống và đối soát giao dịch, hàng đợi, email và tài sản ngoài DB.
- Thêm [diễn tập DR-08 đến DR-13](./RECOVERY_DRILL.md) dùng MySQL 8.0.46 và RabbitMQ 3.13.7 trên mạng Docker riêng. Cả sáu ca đạt với dữ liệu mẫu. Chưa kiểm chứng triển khai ứng dụng thật, gửi email hay lưu chuỗi mới trên Cloudflare R2.

## 2026-12-27 — Diễn tập mất hoàn toàn MySQL chính (1D)

- Sửa cảnh báo `RECOVERY_INCOMPLETE` khi tranh khóa. Mỗi phiên theo dõi việc tự tạo tệp nhật ký và ghi kết quả xác minh. Đã chạy lại DR-01 đến DR-07, kiểm tra riêng phiên thua khóa ở DR-05 và phiên bị ngắt ở DR-06.
- Thêm [bộ diễn tập DR-01 đến DR-07](./RECOVERY_DRILL.md) chạy với MySQL 8.0.46 và kho HTTPS mô phỏng S3 chỉ đọc. Tự tạo mẫu ở sáu schema và ba binlog, gỡ nguồn trước khi khôi phục.
- Kiểm tra độc lập dữ liệu, mốc commit trùng giây, chuỗi bị thiếu hoặc hỏng, sai đích, tranh khóa và nạp dở. Lưu kết quả, số đo và nhật ký đọc bên ngoài volume của đích.
- Đã chạy đủ bảy ca với kho mô phỏng. Còn cần kiểm chứng Cloudflare R2 và xác nhận của người vận hành độc lập.

## 2026-12-27 — PITR độc lập từ R2 (1C)

- CLI lập kế hoạch và nạp Full Backup cùng chuỗi binlog đã lưu khi không còn primary. Hỗ trợ giờ có offset và vị trí giao dịch, chặn mốc mơ hồ trong cùng giây.
- Kiểm tra tọa độ, nguồn, checksum, thứ tự, phạm vi schema và ranh giới commit trước khi nạp. Bổ sung quyền riêng cho đích PITR và xác minh khóa sau khi `mysqlbinlog` thay đổi mã phiên hiển thị.
- Bổ sung [hướng dẫn vận hành](./BACKUP_RECOVERY.md), bộ mẫu binlog MySQL 8.0.46 và kiểm thử thời điểm, giao dịch và lỗi chuỗi.

## 2026-12-27 — Khôi phục Full Backup khi mất primary (1B)

- Thêm cách liệt kê, lập kế hoạch và nạp `FULL_ONLY` từ R2 vào MySQL trống. CLI yêu cầu xác nhận mã kế hoạch cùng UUID và tải lại bản đã chọn để kiểm tra trước khi nạp.
- Giới hạn quyền nạp trong sáu schema, giữ khóa cùng phiên và ghi nhật ký trên volume riêng. Giữ nguyên đích khi có lỗi. Không tự nạp chồng hoặc chuyển ứng dụng.
- Bổ sung [quy trình vận hành](./BACKUP_RECOVERY.md) và thử nghiệm với dump mẫu MySQL 8.0.46 qua kho HTTPS mô phỏng S3. Chưa kiểm thử Cloudflare R2 thật hay phục hồi giao dịch sau snapshot.

## 2026-12-26 — Kiểm tra môi trường recovery độc lập (1A)

- Thêm `docker/recovery/compose.yml` và lệnh `recovery check` trong image Backup. Có thể kiểm tra đích mới khi thiếu MySQL chính, JWT và volume cũ.
- Kiểm tra cấu hình khóa đọc riêng, UUID, hostname, tài khoản, khóa phiên và schema. Chưa đọc object R2 hay nạp dữ liệu ở chế độ độc lập.
- Bổ sung [hướng dẫn vận hành](./BACKUP_RECOVERY.md) và kiểm thử hồi quy cho CLI, quyền Admin và lịch worker.

## 2026-12-26 — Giao diện NhàTốt

- Áp dụng Be Vietnam Pro, minh họa lưu cục bộ, màu nâu be và chế độ tối theo thiết bị cho tám nhóm tính năng.
- Cập nhật thẻ danh mục, thẻ nhà cung cấp, biểu mẫu đặt lịch trượt từ phải, hồ sơ, dòng thời gian lịch hẹn, thông báo và hai khu vực quản lý.
- Bổ sung bộ chọn dạng hộp thoại và đồng hồ xoay. Cả hai truyền giá trị vào trường biểu mẫu hiện có. Giữ nguyên luồng MVVM, API và kiểm tra dữ liệu.
- Mở rộng kiểm thử Chromium cho lưới responsive, menu, chế độ tối, bộ lọc và thao tác chỉnh giờ.

## 2026-12-25 — Chuyển frontend sang MVVM theo tính năng

- Tách Model, ViewModel và View theo [DEC-032](./DECISIONS.md#dec-032--tổ-chức-frontend-theo-mvvm-trong-từng-tính-năng). Giữ các route và hợp đồng API hiện có.
- Sửa lỗi hộp thoại đặt lịch chặn thao tác trên trang đăng nhập khi Next.js giữ màn hình cũ trong DOM.
- Thêm kiểm tra ranh giới giữa các lớp bằng ESLint, test tìm kiếm, thông báo, vòng đời hộp thoại và luồng khách dùng trình duyệt di động.

## 2026-12-23 — Tiêm Clock thay cho Instant.now()

- **Clock bean:** `com.doan1.time.ClockConfiguration` (common) cung cấp `Clock.systemUTC()`. Mỗi `@SpringBootApplication` của service import cấu hình này.
- **Quy ước:** service nhận `Clock` qua constructor và gọi `clock.instant()`. Entity không đọc đồng hồ; thời điểm được truyền vào constructor hoặc method như tham số `Instant`.
- **Phạm vi:** Outbox base class và các publisher (Profile, Catalog, Booking, Review); Identity (`Account`, `RefreshToken`, `PasswordResetToken`, `AccountStatusHistory`, `AuthServiceImpl`, `RefreshTokenService`, `LoginAttemptService`, `JwtTokenService`, `AdminBootstrapConfiguration`, `AccountAdminController`); Profile (entity và service); Catalog (entity và service); Booking; Review; Notification; Backup (`BackupLogBuffer`, `BackupStateStore`, `BackupCompareService`, `BackupService`, `FullBackupService`, `BinlogArchiveService`, `BackupController`); API Gateway (`AuthRateLimitFilter`).
- **Giữ nguyên có chủ ý:** `System.nanoTime()` trong `BackupCompareService` dùng để tính timeout đơn điệu, không phải thời điểm wall-clock nên `Clock` không thay thế được. `JwtTestKeys` trong common vẫn dùng `Instant.now()` vì là helper test.
- **Test:** các test đã cập nhật theo constructor mới. Không có test mới cho hành vi thời gian.
- **Xác minh bằng CI:** Backend CI pass trên commit `37e8877` (run 51273525401): compile, toàn bộ test và `spotless:check` ở cả 9 module. Maven không chạy được cục bộ vì proxy chặn `repo1.maven.org`, nên số liệu dựa trên log CI. Hai lần CI trước đó thất bại: spotless ở `AuthServiceImpl` (cách xuống dòng chuỗi `clock.instant()`) và lỗi compile ở `ProviderProfile` (constructor còn gọi `categoryAssociations` thiếu tham số). Cả hai đã sửa; thứ tự import `Clock` và chữ ký `OutboxPublisher` được sửa trước khi CI chạy.
- **PR:** [#38](https://github.com/chiendoan77/DoAn1/pull/38) từ `refactor/inject-clock` đã merge vào `main` (merge commit `a8517f0`). Backend CI trên `main` pass ở commit này.

## 2026-12-22 — Xác minh CI, test endpoint nội bộ và sửa converter Notification

- **Xác minh bằng CI:** Backend CI thành công trên `100bdfe`, `27c098f` và `2afba01`, gồm spotless. Frontend CI thành công trên `20c7df2`. Maven không chạy được cục bộ vì proxy chặn `repo1.maven.org`, nên số test lấy từ log CI.
- **Test mới:** `ProviderSuspensionTests` (profile, 3), `CatalogProviderSuspensionTests` (catalog, 2), `InternalReviewControllerTests` (review, 2) và `InternalReviewControllerUnconfiguredKeyTests` (review, 1, kiểm tra 503 khi key rỗng).
- **Notification:** bỏ bean `rabbitJsonMessageConverter`; converter JSON chỉ gắn vào listener factory, giống Profile.
- **Tài liệu:** cập nhật `DEVELOPMENT_STATUS.md` với kết quả CI, số test và các bước triển khai (`PROFILE_REVIEW_API_KEY`, migration V3 của Catalog, gọi reconciliation một lần sau deploy).
- **PR:** [#37](https://github.com/chiendoan77/DoAn1/pull/37) đã chuyển từ nháp sang sẵn sàng review và đã được merge vào `main` lúc 16:05Z (merge commit `475094c`; Backend CI `push` trên `main` thành công).
- **Hiệu năng Profile:** thêm `@BatchSize(50)` cho `ProviderProfile.categories` để bỏ N+1 khi liệt kê provider (commit `5584c6a`, chưa có CI).

## 2026-12-21 — Rating theo review, phân quyền tạo provider và đồng bộ lỗi còn lại

- **Ẩn/hiện review cập nhật rating:** review-service phát `ReviewVisibilityChanged` khi Admin đổi trạng thái ẩn; Profile bỏ hoặc cộng lại đóng góp của review vào trung bình. Trước đây review bị ẩn vẫn tính vào rating.
- **Sửa review cập nhật rating:** sửa rating sau khi gửi thay thế đóng góp cũ trong trung bình, thay vì bị bỏ qua.
- **Tạo hồ sơ provider bằng tài khoản:** Admin chỉ tạo hồ sơ hoặc tải ảnh cho tài khoản có role `PROVIDER`. Identity trả thêm trường `role` trong `GET /internal/accounts/{id}/status`.
- **Sửa hồ sơ provider:** category đã được Admin duyệt hoặc từ chối giữ nguyên quyết định; chỉ category mới hoặc đang chờ mới cần duyệt.
- **Số điện thoại:** Identity chấp nhận cùng định dạng với Profile (8–23 ký tự).
- **Khác:** Admin xem đủ mọi trang account; API key nội bộ của Catalog tối thiểu 32 ký tự; BFF không trả 500 khi cookie có encoding sai; đăng xuất xóa trạng thái ở UI kể cả khi gọi server lỗi.
- **Category bị từ chối:** khi provider gửi lại hồ sơ, category đã bị từ chối quay về chờ duyệt; chỉ category đã duyệt được giữ nguyên.
- **Múi giờ booking:** thời gian đặt lịch và hiển thị dùng cố định `Asia/Ho_Chi_Minh`, không phụ thuộc múi giờ thiết bị. Trước đây giờ mặc định của form là giờ UTC.
- **Backup:** bỏ các route alias không prefix (`/restore`, `/logs`, ...) vì không có caller nội bộ; `POST /api/admin/backups/restore` thiếu body trả 400 thay vì 503.
- **Provider bị tạm khóa:** không upload ảnh, không sửa hồ sơ và không đăng ký category mới. Package của provider bị khóa bị ẩn khỏi catalog công khai qua event `ProviderSuspensionChanged` (Catalog giữ bản sao trạng thái khóa; có độ trễ vài giây).
- **Đối soát sau deploy:** `POST /api/admin/providers/reconciliation` tính lại rating cho review đã ẩn trước khi có event ẩn/hiện, và phát lại trạng thái khóa của provider đang bị khóa cho Catalog. Cần đặt `PROFILE_REVIEW_API_KEY` giống nhau ở Profile và Review. Chạy một lần sau deploy; API idempotent nên chạy lại an toàn.
- **Xác minh bằng CI:** Backend CI (`mvn verify`, gồm `spotless:check`) pass trên commit thêm test cho đồng bộ suspend ở Catalog, đối soát rating và chặn sửa hồ sơ khi bị khóa (`ProviderSuspensionTests` ở Profile, `CatalogProviderSuspensionTests` ở Catalog). Maven không chạy được trực tiếp trong môi trường phát triển, nên CI là nguồn xác nhận chính.
- Test thêm: `hiddenReviewStopsCountingAndUnhidingRestoresIt`, `editedReviewReplacesItsContributionInAverage` (đã pass trên Backend CI của PR #34).

## 2026-12-21 — Sửa lỗi Gateway rate limit, khóa đăng nhập và đặt lại mật khẩu

- **Gateway rate limit `/api/auth/**`:** trước đây key là địa chỉ socket nên mọi request qua BFF dùng chung một bucket (10 request/phút cho toàn hệ thống). Nay key là giá trị cuối của `X-Forwarded-For` (BFF ghi đè bằng địa chỉ client mà nginx thêm vào), có dọn key hết hạn để map không phình mãi. BFF (`/api/backend`, `/api/session`, `proxy.ts`, `refresh-coordinator`) chuyển tiếp header này.
- **Khóa đăng nhập:** bộ đếm sai được tính lại từ đầu khi lần khóa trước đã hết hạn (trước đây một lần gõ sai sau khi hết khóa bị khóa lại ngay); logic chuyển sang `LoginAttemptService` với `REQUIRES_NEW` thật sự có hiệu lực và khóa hàng tài khoản khi cập nhật bộ đếm.
- **Đặt lại mật khẩu:** thêm kiểm tra tối đa 72 byte như đăng ký (trả 400, token không bị tiêu hao); giới hạn độ dài tối đa thống nhất 128 ký tự.
- Test thêm: `AuthRateLimitFilterTests`, `AccountLockoutRuleTests`, `AuthLoginAndLockoutTests`, `PasswordResetTests`, `client-ip.test.ts`, `refresh-coordinator.test.ts`. Frontend `vitest` 125/125, `typecheck` và `lint` đạt; test backend mới **chưa được chạy** (cần `mvn -f back-end/pom.xml verify`).

## 2026-12-20 — Đối chiếu code và cập nhật tài liệu

- Đối chiếu tài liệu `docs/` với codebase hiện hành (routes App Router, controllers, surefire reports, Vitest suite, screenshots).
- Sửa các điểm lệch trong `docs/DEVELOPMENT_STATUS.md`: route provider (`/provider/profile` → `/provider-dashboard/profile`, bổ sung `/provider-dashboard/*` theo `proxy.ts`), tham chiếu cũ `security-common` → `common`, số lượng screenshot (`15` → `17` PNG), bổ sung ghi nhận sidebar Admin/shared UI/PITR restore tab và cập nhật số test.
- Cập nhật `docs/TESTING_STRATEGY.md`: chạy `npm --prefix front-end test -- --run` xác nhận **121/121 Vitest tests** trên **29 test files**; ghi chi tiết **169 tests pass** trên 9 module từ surefire XML reports hiện có (54 test classes).
- Cập nhật `docs/KNOWN_LIMITATIONS.md` (ngày 2026-12-20, số backend test 169 và giữ rõ JaCoCo baseline 59.7% đo lần cuối ngày 2026-12-16).
- Cập nhật `docs/ROADMAP.md` (từ mốc cũ 2026-11-30 sang 2026-12-20), `docs/frontend/README.md` (bổ sung `/admin/backups` và sidebar Admin), và `docs/requirements/open-questions.md` (ngày đối chiếu 2026-12-20).
- Dọn code frontend dư và cải thiện bố cục responsive (không đổi màu/shadow): xóa 6 file không còn sử dụng (`service-page.tsx`, `service-page.module.css`, `providers-page.module.css`, `auth-form.module.css`, `notifications-page.module.css`, `site-header.module.css`); xóa các class header/tab dư trong `backups-page.module.css`, sửa offset sticky terminal dưới header (`top: 96px`), thêm breakpoint `<= 1439px` và `<= 1279px` để không bị chật cạnh sidebar Admin; đổi nút menu mobile Admin trong `src/app/admin/layout.tsx` thành thanh bar riêng không đè tiêu đề trang. Xác minh `lint`, `typecheck`, `vitest` (121/121 trên 29 files) và `next build` (24/24 routes) đều pass.
- Dọn code backend dư: xóa field `compare`/constructor 4 tham số/import thừa trong `BackupController` và `SECRET_FIELD` trong `BackupLogBuffer`; xóa endpoint không còn caller `POST /internal/profiles/providers/{providerId}/rating-reviews` (`REVIEW_PROFILE_API_KEY`) và `POST /internal/migration/reviews/import` (`REVIEW_MIGRATION_API_KEY`); đổi tên `MarketplaceCategoryResponse` → `ProviderCategoryResponse` trong `booking-service`. Xác minh `backup-service` (27/27) và `profile-service`/`review-service`/`booking-service` (`BUILD SUCCESS`).
- Chạy kiểm thử toàn bộ và cập nhật `docs/TEST_CASES.csv` (154 dòng: 92 `PASS`, 20 `UNVERIFIED`, 13 `NOT_RUN`, 27 `PLANNED`, 2 `NOT_IMPLEMENTED`): `mvn -f back-end/pom.xml test` (`BUILD SUCCESS`, 169/169 tests), frontend `lint`, `typecheck`, `vitest` (121/121 trên 29 files), `next build` (24/24 routes) và mock Playwright E2E (2/2 pass). Chưa chạy lại `mvn verify` (JaCoCo), full-stack E2E hoặc `npm audit`.

## 2026-12-19 — Hệ thiết kế giao diện và sidebar Admin

- Thêm test token tương phản/chặn hex, thành phần shared Tabs/PageHeader/EmptyState/ResponsiveTable/Textarea/Select.
- Thay điều hướng Admin kéo thả/localStorage bằng sidebar cố định và menu mobile.
- Chuẩn hóa trang Backup sang PageHeader và Tabs dùng chung.
- Tăng độ rõ các hộp thoại: nền che tối hơn, blur nhẹ, viền đậm, bóng lớn và nền hộp trắng đục.
- Hộp thoại đặt lịch vừa chiều cao viewport và cuộn nội dung; trạng thái thiếu ảnh và URL tải lỗi được phân biệt rõ.

## 2026-12-19 — Nhật ký, diễn tập và so sánh backup

- Thêm khung nhật ký in-memory, diễn tập restore thủ công vào `mysql-recovery` và API so sánh dữ liệu primary/recovery.
- Hỗ trợ khóa R2 restore tùy chọn; Compose không còn yêu cầu cặp `R2_RESTORE_*` bắt buộc.
- Cập nhật trang Admin Backup thành bố cục tab và terminal poll 5 giây; không thêm restore ghi đè MySQL chính.
- Cho Admin chọn Full Backup và thời điểm PITR để khôi phục vào `mysql-recovery`, có giới hạn thời gian và xác nhận riêng.
- Ghi rõ giới hạn so sánh, che cột nhạy cảm theo tên và runbook dừng hẳn trước restore thủ công.
- Sửa đọc output MySQL có byte nhị phân để so sánh không trả 503; runtime xác minh diễn tập PASS và so sánh `doan1_identity` trả 200.

## 2026-12-19 — Chất lượng API và gỡ restore MySQL chính

- Chuẩn hóa error response với RFC 7807: giữ `status`, `detail`, `errors` và bổ sung `code`; thêm mã cho 405/413/415/406 và gắn mã nghiệp vụ vào các tình huống thực tế.
- Gỡ toàn bộ restore schema trực tiếp sang MySQL chính khỏi backend, UI, Compose và tài liệu. PITR sang recovery instance được giữ nguyên.
- Dọn số test trước/sau sẽ được cập nhật từ output Maven/Vitest cuối lần chạy.
- Thay 6 test authorization cố định bằng test quét `RequestMappingHandlerMapping`; thêm notification; test nội bộ kiểm `/internal/**`.
- Đổi 294 CSS module declarations sang tên camelCase mô tả vai trò, giữ nguyên tập thuộc tính CSS.

## 2026-12-16 — PITR schema restore về MySQL chính

- Thêm preview so sánh row count theo bảng giữa recovery và MySQL chính, sau đó cho Admin phục hồi riêng một schema với xác nhận dừng ghi dữ liệu.
- Tạo tài khoản restore MySQL riêng, backup schema đích để rollback và cập nhật hướng dẫn vận hành; runtime restore chưa được diễn tập.

## 2026-12-16 — Chuẩn hóa role constants và pagination backend

- Thay role literals trong backend bằng `Roles.*`, áp dụng `PaginationUtils` cho page/size đầu vào và thêm reflection tests bảo vệ các endpoint `/admin/` bằng role ADMIN.
- Cập nhật quy ước phân trang trong tài liệu API; Catalog tiếp tục trả HTTP 400 cho page/size ngoài giới hạn.

## 2026-12-16 — Chuẩn hóa báo cáo bảo mật và CI badges

- Thêm chính sách báo cáo lỗ hổng ở root với phạm vi hỗ trợ rõ ràng; thêm badge Backend CI và Frontend/Docker CI vào README.
- Giữ hai ảnh giao diện hiện có trong README.

## 2026-12-16 — Ghi nhận hạn chế đã biết

- Thêm một trang ghi rõ giới hạn API key/MySQL, Payment deferred, phạm vi full-stack E2E, coverage mới nhất, advisory frontend chưa triage và mức xác minh OpenAPI.
- Liên kết trang từ README gốc, mục lục docs và cập nhật số liệu backend sau `mvn verify`.

## 2026-12-16 — Kiểm tra ownership schema trong CI

- Thêm script quét Java/Flyway của domain services để chặn tham chiếu trực tiếp tới schema của service khác và chạy script trong Backend CI.
- Ghi rõ ngoại lệ `backup-service` chỉ dành cho vận hành backup đa-schema.

## 2026-12-16 — Ghim phiên bản image hạ tầng

- Ghim MySQL, RabbitMQ và Nginx ở phiên bản patch cụ thể; đã pull thử cả ba tag thành công.

## 2026-12-16 — Chuẩn hóa xác thực API key nội bộ

- Gom so sánh `X-Service-Api-Key` vào `security-common`, từ chối key thiếu/rỗng và giữ nguyên status cùng ngưỡng cấu hình hiện có.
- Bổ sung unit test cho key hợp lệ, không hợp lệ, thiếu/rỗng và hướng dẫn giới hạn/rotation key.

## 2026-12-16 — Chuẩn hóa bằng chứng kiểm thử

- Thay đường dẫn `target/` trong sổ testcase bằng class/method và lệnh chạy; chuyển 20 mục thiếu test tự động tương ứng sang `UNVERIFIED`.
- Đổi ID testcase Gateway bị trùng từ `GW-008` thành `GW-009`.

## 2026-12-16 — Đóng gói frontend standalone

- Chuyển image frontend sang multi-stage/standalone, chạy bằng user `node` và kiểm tra sức khỏe qua `/api/health`.

## 2026-12-16 — Tăng tái sử dụng cache cho image backend

- Tách bước copy POM và tải dependencies Maven khỏi source; dùng BuildKit cache `/root/.m2` cho backend và backup-service.

## 2026-12-16 — Giới hạn tài nguyên Compose

- Đặt giới hạn bộ nhớ theo mức dùng đo được và restart policy cho các container; giới hạn heap JVM theo bộ nhớ được cấp.

## 2026-12-16 — Tách Actuator của Gateway khỏi API port

- Chuyển health/metrics Gateway sang cổng quản lý nội bộ, cập nhật healthcheck và target Prometheus; API port không còn phục vụ endpoint Actuator.

## 2026-12-16 — Thêm hướng dẫn đóng góp và template PR

- Chuẩn hóa nhánh, Conventional Commits, lệnh test trước PR và checklist bảo vệ service ownership/secrets.

## 2026-12-16 — Nén lossless ảnh screenshots

- Nén lại IDAT cho 7/15 ảnh PNG khi kích thước giảm; kiểm tra CRC và xác nhận pixel stream/metadata không đổi. Tổng dung lượng giảm 111,630 byte.

## 2026-12-16 — Đồng bộ hướng dẫn phát triển và triển khai

- Bổ sung Makefile targets, lệnh test và cách tạo JWT keys trên Linux/macOS; làm rõ biến Compose bắt buộc, placeholder và cấu hình optional integration.

## 2026-12-16 — Đồng bộ trạng thái và quyết định kiến trúc

- Cập nhật inventory Maven, phạm vi shared modules, số liệu test/coverage và trạng thái full-stack E2E theo bằng chứng mới hơn.
- Ghi rõ quyết định module dùng chung, DB user theo schema và OpenAPI chỉ dành cho profile development.

## 2026-12-16 — Viết gọn README gốc

- Tập trung mô tả dự án, ảnh giao diện, kiến trúc, service/port, quick start và liên kết tài liệu; phạm vi thực hiện tiếp tục được theo dõi trong Development Status.

## 2026-12-16 — Ghi rõ OpenAPI của Backup không publish ra host

- Sửa bảng OpenAPI để không chỉ dẫn `localhost:8090`; Backup chỉ nghe trong Docker network của Compose.

## 2026-12-16 — Đưa sơ đồ cấu trúc vào README

- Chuyển cây source hai cấp vào README gốc, xóa tài liệu cấu trúc trùng và cập nhật các liên kết còn lại.

## 2026-12-16 — Hợp nhất tài liệu frontend

- Gộp yêu cầu, kiến trúc và tích hợp API frontend vào một README; giữ UI design riêng và phân biệt chức năng hiện có với các mục chưa triển khai.
- Rút `front-end/README.md` về cách chạy và cấu trúc thư mục; cập nhật mục lục tài liệu.

## 2026-12-16 — Chuẩn hóa API reference và hướng dẫn tích hợp

- Rút API reference về route summary, OpenAPI và quy ước contract; giữ chi tiết method/schema trong OpenAPI và README của service sở hữu.
- Loại bảng route trùng khỏi Integration Guide để tài liệu tập trung vào thiết lập client, xác thực và ví dụ gọi API.

## 2026-12-16 — Hợp nhất tài liệu database

- Đưa inventory MySQL, quyền user theo schema và ownership vào `docs/database/`; thay ERD chữ bằng Mermaid.
- Ghi rõ một server MySQL dùng nhiều schema, không có truy vấn chéo domain và ngoại lệ credential backup.

## 2026-12-16 — Hợp nhất kiến trúc và tổng quan

- Hợp nhất kiến trúc, thiết kế hệ thống và tổng quan dự án thành `docs/ARCHITECTURE.md` với Mermaid và ranh giới service hiện hành.
- Cập nhật các sơ đồ/luồng liên quan; xóa mô tả service Marketplace/Payment đã bị loại bỏ.

## 2026-12-16 — Hợp nhất yêu cầu dự án

- Tập trung business, functional và non-functional requirements vào `docs/requirements/README.md`; giữ `open-questions.md` và cập nhật trạng thái theo implementation hiện hành.
- Xóa file root trùng lặp; cập nhật link trong mục lục sang `docs/requirements/README.md`.

## 2026-12-16 — Loại tài liệu service không tồn tại

- Chuyển yêu cầu và ràng buộc payment còn giá trị thành mục kế hoạch deferred trong Roadmap; loại hai thư mục tài liệu Payment/Marketplace khỏi danh sách service.
- Xác nhận Marketplace chỉ là tên nhóm màn hình frontend; bỏ mô tả service/migration source đã bị DEC-018 loại bỏ.

## 2026-12-16 — Hợp nhất tài liệu service

- Gộp API, kiến trúc, dữ liệu, yêu cầu và quy tắc từng service đang triển khai vào một README/service.
- Sửa các mô tả stale về Booking, Review và legacy Marketplace theo status/code hiện tại; cập nhật liên kết API.

## 2026-12-16 — E2E đăng ký và đặt lịch với backend thật

- Tách Playwright full-stack thành `npm run test:e2e:full`; job CI riêng chỉ chạy qua `workflow_dispatch`, không ảnh hưởng job E2E mock.
- Test chạy frontend, Gateway, MySQL, RabbitMQ, các service và Mailpit trên Compose; tạo provider/package qua API sở hữu rồi kiểm tra browser đăng ký, xác minh email, đăng nhập và booking đã lưu.
- Sửa Booking lấy tên danh mục từ API Catalog thay vì trường `name` không có trong Profile internal response, tránh lỗi 500 khi tạo lịch.
- Xác minh: full-stack Playwright 1/1, mock Playwright 2/2; tất cả container healthy, không OOM-kill. Contract test Booking-Catalog mới xác nhận lấy tên danh mục.

## 2026-12-15 — Siết cấu hình Compose, MySQL và CI

- Bỏ mật khẩu/secret mặc định trong Compose; yêu cầu cấu hình qua `.env` và thêm sáu tài khoản DB giới hạn theo schema cho domain services. Tài khoản backup đa-schema vẫn là ngoại lệ vận hành cần quyết định nếu cấm tuyệt đối quyền chéo schema.
- Xác nhận các host port Compose chỉ bind loopback; bổ sung script OpenSSL tạo JWT RS256 3072-bit, Makefile, Dependabot và CI path/concurrency filters cùng bước kiểm tra Compose/build image.
- Xác minh: backend 98 tests, frontend 109 tests cùng lint/typecheck/build, Compose config với `.env.example` và cú pháp script shell pass. MySQL cô lập xác nhận user Identity có DDL trong schema sở hữu và bị từ chối DDL chéo schema; các user khác và volume hiện hữu chưa được kiểm thử. `npm ci` ghi nhận 8 advisory (7 moderate, 1 critical).

## 2026-12-10 — Xác thực email khi đăng ký

- Tài khoản mới nhận mã xác thực 8 chữ số qua SMTP và phải xác minh email trước khi đăng nhập; mã có hạn 10 phút, tối đa 5 lần nhập sai và cooldown gửi lại 60 giây.
- Tài khoản hiện hữu được giữ xác thực; frontend đăng ký có bước nhập mã và gửi lại, chỉ đăng nhập/tạo hồ sơ sau khi xác minh thành công.
- Thêm API verify/resend và migration Identity V8; mã lưu dạng hash, resend dùng phản hồi chung để tránh tiết lộ tài khoản.

## 2026-12-10 — Bảo đảm thông báo email khi duyệt nhà cung cấp

- Quyết định duyệt/từ chối hồ sơ provider được ghi vào transactional outbox cùng transaction với cập nhật trạng thái và audit, tránh mất event khi RabbitMQ tạm thời lỗi.
- Email thông báo duyệt hồ sơ dùng tiêu đề tiếng Việt dễ hiểu; email vẫn opt-in và cần SMTP/Identity service key theo hướng dẫn Mailpit.
- Luồng quên mật khẩu tiếp tục dùng liên kết đặt lại một lần hết hạn sau 1 giờ; không gửi mật khẩu rõ qua email.

## 2026-12-09 — Upload ảnh hồ sơ lên Cloudflare R2

- Thay nhập URL bằng chọn ảnh cho avatar khách hàng, hồ sơ/đăng ký nhà cung cấp và Admin tạo hồ sơ provider.
- Profile API xác thực JWT role và nội dung ảnh JPEG/PNG/WebP tối đa 5 MB; credentials upload dùng riêng, tách khỏi Backup service.
- Ảnh customer/provider dùng chung bucket `doan1` và public URL; object được tách bằng prefix `customers/` và `providers/`. URL được lưu bằng các trường profile hiện có, không cần migration.
- Nếu cập nhật ảnh provider thất bại, hộp xác nhận hiển thị hướng dẫn theo HTTP status/mã R2 an toàn; lỗi 5xx Gateway hiển thị status và mã request để tra log. Không trả raw provider message, stack trace hoặc credentials.
- Đã xác minh focused Profile tests (25) và frontend tests (33). Chưa xác minh upload thực tới R2 vì cần credentials được cấu hình.

## 2026-12-09 — Chuyển Backup Worker sang Java

- Thay Python worker trong Docker Compose bằng Java Spring Boot `backup-service`; giữ nguyên API Admin, Gateway authorization, định dạng R2 và volume trạng thái để tương thích.
- Thêm backup service vào Maven reactor và route Gateway; bổ sung tài liệu ownership, deployment, backup/recovery và quyết định kiến trúc.
- Xóa source Python, dừng container worker cũ và chuyển Compose sang Java; giữ nguyên MySQL/state volumes. Java healthy; scheduled full backup và binlog archive thành công trên R2 sau khi sửa quyền file trạng thái cũ.
- Xác minh 19 focused Maven tests, Docker Compose config và Docker image build. PITR runtime bằng Java chưa được chạy.

## 2026-12-09 — Cloud Database Backup và PITR

- Thêm MySQL binary logging, Python Backup Worker (được thay bằng Java Backup Service trong mục cập nhật phía trên), Cloudflare R2 archive và MySQL recovery instance độc lập.
- Thêm API `/api/admin/backups/**` qua Gateway và giao diện `/admin/backups` cho ADMIN.
- Full backup sử dụng gzip, SHA256 và mysqldump với single transaction, routines, triggers và events.
- Restore phải xác nhận rõ ràng và chạy trên recovery instance; chưa tự ghi đè MySQL chính.
- Thêm tài liệu vận hành tại [Backup và Recovery](./BACKUP_RECOVERY.md).
- Đã kiểm thử MySQL 8 cô lập với S3Mock và Cloudflare R2 test bucket: Full Backup, SHA256 read-back, Binlog archive và PITR replay vào recovery instance đều thành công; MySQL chính không bị thay đổi. Test objects được giữ trong bucket riêng để kiểm tra.

## 2026-12-04 — Danh mục dịch vụ động và duyệt danh mục nhà cung cấp

- Catalog là nguồn dữ liệu danh mục; Admin có thể tạo, sửa và bật/tắt danh mục, còn API công khai chỉ trả danh mục đang hoạt động. API nội bộ được bảo vệ bằng service API key.
- Profile hỗ trợ đăng ký không giới hạn danh mục bổ sung với trạng thái duyệt độc lập; provider vẫn được hiển thị và nhận lịch ở danh mục đã duyệt trong khi yêu cầu mới chờ Admin. Catalog kiểm tra eligibility theo category; quota booking hai lịch mở/category của khách được giữ nguyên.
- Frontend dùng danh mục động cho menu, trang dịch vụ, biểu mẫu và trang Admin; route `/services/[category]` hỗ trợ các slug cũ `cleaning` và `repair`.
- Làm mới toàn bộ 15 ảnh giao diện và bổ sung ảnh Admin quản lý danh mục cùng duyệt yêu cầu danh mục.
- Xác minh: `mvn test` toàn reactor BUILD SUCCESS (73/73); frontend lint, typecheck và Vitest (84/84 trên 19 test files) pass; `next build --webpack` và `docker compose config -q` pass. Playwright E2E với mock Gateway pass 2/2 tại local; chưa xác minh Flyway migrations mới trên MySQL/Compose runtime hoặc E2E với backend thật.

## 2026-12-02 — Thiết kế lại hồ sơ nhà cung cấp

- Bố trí ảnh xem trước, tên, số liên hệ, khu vực và danh mục ở cột riêng; biểu mẫu chỉnh sửa nằm bên cạnh trên desktop và xếp dọc trên màn hình nhỏ.
- Thiết kế lại thông báo trạng thái duyệt, lý do từ chối, lỗi lưu và cảnh báo quy định duyệt lại theo từng trạng thái.
- Xác minh: frontend lint/typecheck pass, Vitest 72/72; `next build --webpack` và Docker Compose production build pass. Frontend healthy, homepage HTTP 200.

## 2026-12-02 — Đồng bộ số điện thoại hồ sơ nhà cung cấp và gói dịch vụ

- Cho phép provider sửa tên, số điện thoại và ảnh trong hồ sơ; thay đổi vẫn chuyển hồ sơ về `PENDING` và cần Admin duyệt lại.
- Thêm trường số điện thoại nullable bằng migration Profile V7; chỉ endpoint hồ sơ riêng của provider trả trường này, không thêm vào dữ liệu công khai.
- Form gói dịch vụ ưu tiên số điện thoại trong hồ sơ, fallback sang số đã đăng ký khi hồ sơ cũ chưa có số; khóa nhập thủ công. Fallback không ghi hồ sơ và không làm mất trạng thái duyệt; vẫn chặn tạo gói nếu chưa được duyệt hoặc không có số ở cả hai nguồn.
- Xác minh: `mvn test` toàn reactor BUILD SUCCESS (65 tests); frontend lint/typecheck, Vitest 70/70 trên 16 test files và production build đều pass.
- Rebuild riêng frontend Compose hoàn tất; frontend healthy và homepage trả HTTP 200. Browser kiểm tra route provider khi chưa đăng nhập được chuyển về login; chưa kiểm tra trực quan bằng phiên provider đã xác thực.
- Rebuild Compose áp dụng Flyway V7 lên schema MySQL đang dùng; Profile và frontend healthy, homepage HTTP 200. Không xóa database volume.

## 2026-12-02 — Hiển thị lỗi validation khi tạo gói dịch vụ

- Catalog trả HTTP 400 với `detail` và lỗi theo từng trường cho request tạo/cập nhật gói không hợp lệ; thông báo validation của request tạo gói được Việt hóa.
- Form provider giới hạn điện thoại, thời lượng và giá theo DTO Catalog, tránh gửi các giá trị chắc chắn bị từ chối.
- Xác minh `mvn test` toàn reactor: 63/63; frontend lint/typecheck pass và Vitest 63/63 trên 15 test files. Chưa chạy lại production build.

## 2026-12-01 — Đồng bộ API key nội bộ

- Thay toàn bộ 7 khóa nội bộ local đang dùng bằng giá trị ngẫu nhiên đúng 32 ký tự; các biến môi trường ở hai đầu của từng cặp được xác minh khớp nhau. Cập nhật `.env.example` dùng placeholder 32 ký tự và hướng dẫn yêu cầu mọi khóa dài tối thiểu 32 ký tự.
- Recreate Identity, Profile, Catalog, Booking, Review và Notification; cả sáu service healthy. Probe các API nội bộ xác nhận khóa hợp lệ vượt qua bước xác thực. Không thay đổi database hoặc volume; chưa xác minh gửi email SMTP.
- Xác minh `docker compose config -q`, backend `mvn test` (62/62), frontend lint/typecheck và Vitest (60/60) đều thành công.

## 2026-12-01 — Sửa khóa nội bộ Catalog–Profile

- Khóa placeholder `CATALOG_PROFILE_API_KEY` dài 29 ký tự, không đạt yêu cầu tối thiểu 32 ký tự của Profile; cập nhật `.env.example` và hướng dẫn cấu hình.
- Thay placeholder trong `.env` local (Git ignore) bằng khóa ngẫu nhiên 32 byte dùng chung cho Catalog và Profile. Hai service healthy; probe nội bộ qua được xác thực API key và đi tới bước kiểm tra Identity. Không thay đổi database hoặc volume.

## 2026-12-01 — Sửa khóa nội bộ Profile–Identity

- Placeholder `PROFILE_IDENTITY_API_KEY` trong `.env.example` chỉ dài 30 ký tự, thấp hơn mức tối thiểu 32 ký tự mà Profile yêu cầu. Đã cập nhật placeholder và hướng dẫn cấu hình.
- Thay khóa placeholder trong `.env` local (file Git ignore) bằng khóa ngẫu nhiên 32 byte; Identity và Profile nhận cùng giá trị. Hai service healthy sau khi recreate; API nội bộ Identity xác thực khóa thành công (UUID không tồn tại trả 404, không phải 401/503). Chưa chạy lại thao tác gửi hồ sơ provider end-to-end.

## 2026-12-01 — Đưa người dùng về trang chủ sau đăng nhập

- Sau đăng nhập, cập nhật SessionProvider để header nhận đúng trạng thái tài khoản; CUSTOMER/PROVIDER mặc định về trang chủ, vẫn ưu tiên đường dẫn `next` hợp lệ, ADMIN tiếp tục vào `/admin/providers`.
- Thêm kiểm thử hồi quy cho điều hướng sau đăng nhập và giữ `next` hợp lệ. Frontend lint, typecheck, production build đều pass; Vitest 60/60 trên 14 test files.

## 2026-12-01 — Loại bỏ request phiên 401 và CSS preload thừa

- `SessionProvider` kiểm tra cookie phiên qua `GET /api/session` trước khi gọi `/me`; khi không có cookie, khách truy cập được xem như ẩn danh mà không phát request 401. Endpoint chỉ trả boolean, không tiết lộ cookie/token.
- Tắt prefetch cho liên kết đăng ký đối tác ở header/footer. CSS riêng của `/register` không còn bị preload khi khách chỉ mở trang chủ.
- Xác minh lint, typecheck, production build và Vitest 58/58 trên 14 test files. Browser trên homepage ghi nhận không có console warning/error, chỉ gọi `/api/session`; không còn CSS preload thừa. Frontend container healthy.

## 2026-12-01 — Tách hồ sơ khách hàng khỏi lịch sử hoạt động

- Thêm trang `/account` để khách hàng xem và cập nhật hồ sơ riêng; `/history` chỉ còn lịch hẹn, thao tác đặt lịch và đánh giá. Hồ sơ nhà cung cấp tiếp tục quản lý tại `/provider/profile`.
- Liên kết hỗ trợ mở màn hình soạn thư Gmail tới `support@nhatot.vn` trong tab mới thay vì phụ thuộc ứng dụng xử lý `mailto:` của hệ điều hành. Người dùng cần đăng nhập Gmail để gửi; chưa gửi hoặc kiểm chứng email thực tế.
- Bổ sung kiểm thử hồi quy cho trang hồ sơ, tách hồ sơ khỏi lịch sử và liên kết hỗ trợ.
- Xác minh frontend: lint, typecheck, production build đều pass; Vitest 58/58 trên 14 test files. Container frontend healthy, trang chủ trả HTTP 200 và `/account` chuyển khách chưa đăng nhập tới trang login. Không đụng tới volume/database.

## 2026-12-01 — Giai đoạn 5: Xác minh tích hợp và chốt tài liệu

- Chạy lại `mvn test` toàn reactor: BUILD SUCCESS, 62/62 tests; frontend lint, typecheck, Vitest 58/58 trên 14 test files và production build đều pass.
- `docker compose --profile mail up --build -d` thành công trên project cô lập mới với thông tin DB tạm thời nhất quán; 14 container khởi động, các container có healthcheck đều healthy. Gateway, frontend và Mailpit trả HTTP 200.
- Xác minh password-reset qua SMTP Mailpit: nhận email, reset mật khẩu, đăng nhập bằng mật khẩu mới và từ chối token đã dùng lần hai.
- Ghi nhận luồng đăng ký/duyệt provider và gói, hoàn tất/hủy booking, gửi và Admin ẩn review, inbox/email notification; cập nhật 6 ảnh mới và bộ ảnh 13 trạng thái. Screenshot capture chạy lại 1/1; cảnh báo hydration ban đầu không tái hiện.
- Hai Playwright E2E test body báo pass nhưng teardown không kết thúc sạch; trạng thái xác minh tổng thể là **NOT_RUN**, không tính là đạt. Lần chạy lại stack cũ trước đó lỗi xác thực MySQL do credential không được giữ; volume cũ không bị xóa, còn stack xác minh mới dùng project/volume riêng.

## 2026-12-01 — Giai đoạn 4: Email demo và Notification SMTP

- Thêm Mailpit vào Compose profile `mail` (mặc định không chạy), bind SMTP 1025 và inbox 8025 vào loopback; cấu hình SMTP Identity/Notification và hướng dẫn Gmail App Password chỉ ở dạng placeholder.
- Thêm Identity internal API chỉ trả email, bảo vệ bằng `NOTIFICATION_IDENTITY_API_KEY` riêng; Notification tra cứu qua HTTP có timeout, gửi plain-text SMTP và retry tối đa 3 lần. Lỗi email được log, không làm mất inbox notification; email vẫn opt-in.
- Kiểm chứng trên stack Compose cô lập: password-reset email tới Mailpit, reset token được chấp nhận và login bằng mật khẩu mới thành công; sự kiện BookingCompleted gửi hai email qua Identity lookup tới Mailpit.
- Xác minh `mvn test` BUILD SUCCESS, 62/62 backend tests; frontend lint/typecheck pass và Vitest 42/42. `docker compose --profile mail config -q` hợp lệ, Mailpit không được liệt kê khi profile tắt.

## 2026-12-01 — Giai đoạn 3: Bảo vệ route và error boundaries frontend

- Thêm Next.js Proxy xác minh chữ ký JWT RS256, issuer, audience, hạn dùng và role trước khi render route Admin, Provider, lịch sử và tài khoản; refresh token được rotation qua helper BFF hiện có và token vẫn chỉ nằm trong HttpOnly cookies.
- Thêm not-found, route error, global error và loading UI; cấu hình Docker Compose truyền public key xác minh JWT, cập nhật hướng dẫn chạy local.
- Thêm Vitest cho role mapping/chữ ký/redirect và Playwright case cho khách chưa đăng nhập.
- Xác minh `mvn test` BUILD SUCCESS (57 backend tests); frontend lint/typecheck pass, Vitest 42/42. Hai Playwright test body pass nhưng runner không thoát sau 45 giây; teardown/CLI exit chưa được xác minh.

## 2026-12-01 — Giai đoạn 2: Giao diện Admin đánh giá và nhà cung cấp

- Thêm `/admin/reviews` với phân trang, hiển thị đánh giá ẩn/hiện, hộp thoại bắt buộc lý do và liên kết điều hướng Admin.
- Mở rộng `/admin/providers`: danh sách mọi hồ sơ có trạng thái suspension, xác nhận khóa/mở khóa và form tạo hồ sơ từ tài khoản provider đang hoạt động; validation backend hiển thị theo trường.
- Bổ sung `GET /api/admin/providers` trong Profile service vì endpoint suspension sẵn có không có API liệt kê hồ sơ đã duyệt/đang khóa. Không thêm migration.
- Xác minh `mvn test` toàn reactor 57/57 PASS; frontend lint/typecheck PASS và Vitest 38/38 trên 9 test files.

## 2026-12-01 — Giai đoạn 1: Đồng bộ Gateway route với Catalog controller

- Bỏ route `/api/admin/categories/**` vì Catalog hiện chỉ có Admin package moderation, không có Admin category controller.
- Thêm regression test xác nhận route Admin packages còn hoạt động và route Admin categories không bị bắt nhầm; ghi bảng path ↔ controller trong API Gateway docs.
- Xác minh `mvn clean test` toàn reactor: 56/56 PASS; frontend `npm run lint`, `npm run typecheck` và `npm test` đều pass (Vitest 29/29).

## 2026-11-30 — Xác minh backend sau khi cài Maven

- Cài Apache Maven 3.10.2 cho user trên máy phát triển và chạy `mvn -f back-end/pom.xml test`: toàn reactor BUILD SUCCESS, 55/55 tests pass, không có failure/error/skip.
- Cập nhật bằng chứng trong `docs/TEST_CASES.csv`, gồm password reset với mail sender mock, danh sách Admin, provider sort, lọc package theo provider, booking Admin review và kiểm tra đồng thời.
- Sửa cấu hình test Identity để tắt mail health indicator khi dùng sender mock và sửa JSON test fixtures Booking sang chuỗi Java hợp lệ.

## 2026-11-30 — Giai đoạn 7: Kiểm thử frontend và tải

- **Vitest:** Cấu hình Vitest, Testing Library và môi trường jsdom; bổ sung kiểm thử auth form, UI dùng chung (Button/FormField/ConfirmDialog) và booking history.
- **Playwright:** Thêm Chromium E2E mô phỏng qua API route để kiểm tra khách chọn nhà cung cấp, chọn gói và gửi yêu cầu đặt lịch; chạy đạt **1/1**. Bổ sung ảnh chụp trang chủ và đăng nhập bằng capture spec.
- **k6:** Thêm script smoke trang chủ và tải lối vào trang đặt lịch dưới `tools/k6/`; CI chạy smoke trên production frontend sau build.
- **CI:** Node 22 chạy Vitest và Playwright cùng lint/typecheck/build; sau build, k6 smoke kiểm tra production frontend; Docker Compose validation giữ nguyên. Xác minh cục bộ: production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, p95 82 ms với 5 VU trên Next.js dev server (không đại diện backend/production capacity).
- **Đối chiếu audit:** Sửa số liệu test case, mô tả chính xác phạm vi E2E mock/k6 CI và phân biệt API tạo hộ provider đã có với giao diện còn thiếu.
- **Admin & marketplace:** Nối tìm kiếm nhà cung cấp theo từ khóa/rating/sort với API server-side có phân trang; tải gói theo đúng provider; bổ sung danh sách tài khoản Admin, thao tác khóa/kích hoạt có lý do và giao diện Admin tra cứu/lọc booking chỉ đọc. Cập nhật docs theo hành vi code/test hiện tại: Admin logout thu hồi phiên nhưng giữ tài khoản.
- **Password reset:** Ngừng trả reset token trong API response; thêm email reset qua SMTP cấu hình riêng và form quên/đặt lại mật khẩu. SMTP tắt mặc định cho đến khi người triển khai cấu hình thông tin gửi thư.
- **Booking review:** Theo lựa chọn của người dùng, booking mở thứ hai/category/customer chuyển sang `PENDING_ADMIN_REVIEW`, giữ quota và slot; Admin xem request cùng booking mở trước đó rồi approve/reject. Lần ba bị chặn; khách được hủy trong lúc chờ. Thêm migration V6/V7, row locks cho quota/slot, API/UI review context, audit Admin actor/time và test.
- **BFF & notification audit:** Đồng bộ các request refresh-token đồng thời để tránh rotate lặp cùng refresh token. Làm rõ email notification chưa có recipient lookup/SMTP và ngừng ghi subject/content/recipient vào log khi placeholder được bật.
- **Chỉnh chính xác Giai đoạn 4:** `EmailNotificationChannel` khi được bật chỉ log payload, không gửi SMTP; phần mô tả MailHog/dispatch trong mục Giai đoạn 4 là quá mức và không chứng minh đã có email ngoài ứng dụng.

## 2026-11-30 — Giai đoạn 8: Bộ ảnh giao diện

- Bổ sung capture spec và mục lục tại `tools/screenshots/capture.spec.ts` và `docs/screenshots/README.md`; tạo ảnh trang chủ, danh mục dịch vụ, form đăng ký/đăng nhập, cửa sổ đặt lịch đã điền thông tin và màn hình ADMIN duyệt hồ sơ (kèm hộp thoại xác nhận). Capture chạy đạt **1/1**; dữ liệu provider/booking là mock.

## 2026-11-30 — Giai đoạn 6: Bảo mật và vận hành

- **Account lockout (FR-SEC-01):** Thêm Flyway `V7__add_account_lockout.sql` bổ sung hai cột `failed_login_attempts` (INT NOT NULL DEFAULT 0) và `locked_until` (TIMESTAMP NULL) vào bảng `accounts`. Sau 5 lần đăng nhập sai liên tiếp, tài khoản bị khoá tạm 15 phút và trả HTTP 429. Khi đăng nhập thành công, bộ đếm và thời gian khoá được reset. Sử dụng `REQUIRES_NEW` transaction để counter được persist kể cả khi request kết thúc bằng lỗi.
- **Admin audit log — Profile (FR-SEC-02):** Thêm Flyway `V6__create_admin_audit_logs.sql` trong `profile-service`, entity `AdminAuditLog` và repository tương ứng. Các thao tác ADMIN được ghi log: `PROVIDER_APPROVED`, `PROVIDER_REJECTED`, `ADMIN_CREATE_PROVIDER`, `PROVIDER_SUSPENDED`, `PROVIDER_UNSUSPENDED`. AdminId được lấy từ JWT Principal.
- **Admin audit log — Review (FR-SEC-02):** Thêm Flyway `V3__create_admin_audit_logs.sql` trong `review-service`, entity `ReviewAdminAuditLog` và repository. Kiểm duyệt đánh giá (`REVIEW_HIDDEN`, `REVIEW_UNHIDDEN`) được ghi log kèm lý do.
- **Nginx reverse proxy (FR-OPS-01):** Thêm service `nginx` vào `docker-compose.yml` với Docker Profile `nginx` (không khởi động mặc định). Cấu hình mẫu đầy đủ tại `docker/nginx/nginx.conf`: redirect HTTP→HTTPS, TLS 1.2/1.3, security headers (HSTS, X-Frame-Options, X-Content-Type-Options, X-XSS-Protection), upstream proxy tới gateway và frontend. Thư mục `docker/nginx/certs/` với `.gitignore` bảo vệ file cert thật.
- **CI workflow:** File `.github/workflows/frontend-and-docker.yml` tích hợp job frontend (lint + typecheck + build) và job `docker-ci` (validate `docker compose config`).
- **Kiểm thử tự động:** Thêm test `accountIsTemporarilyLockedAfterFiveFailedLoginAttempts` xác minh lockout hoạt động đúng. Thêm verify audit log vào test `adminCanModerateReview`. Tổng backend tests: **53/53 PASS 100%** (tăng từ 49).

## 2026-11-29 — Giai đoạn 4: Thông báo ngoài ứng dụng

- **NotificationChannel Interface:** Thêm interface `NotificationChannel` (`name()`, `isEnabled()`, `send(...)`) trong `notification-service` cho phép cắm nhiều kênh thông báo ra bên ngoài mà không phá vỡ logic lưu trữ thông báo nội bộ.
- **Trạng thái lúc đó:** `EmailNotificationChannel` mới là placeholder; bật `NOTIFICATION_EMAIL_ENABLED` chưa gửi SMTP. Kết nối tra cứu Identity, gửi thư và demo Mailpit được triển khai sau trong mục Giai đoạn 4 ngày 2026-12-01.
- **Kiểm thử tự động:** Unit test lúc đó chỉ xác minh dispatch tới adapter đang bật; không phải bằng chứng gửi thư ngoài ứng dụng.

## 2026-11-29 — Giai đoạn 3: Tài khoản, đánh giá, tìm kiếm nâng cao

- **Quên mật khẩu & Đặt lại mật khẩu (FR-ID-08):** Thêm Flyway `V6__create_password_reset_tokens.sql` lưu mã băm SHA-256 dùng một lần, hạn 1 giờ; endpoint `POST /api/auth/forgot-password` áp dụng cơ chế chống dò tài khoản (phản hồi đồng nhất bất kể tài khoản tồn tại hay không); endpoint `POST /api/auth/reset-password` kiểm tra mã hợp lệ, cập nhật mật khẩu mã hóa BCrypt và thu hồi toàn bộ session/refresh token hiện có.
- **Đánh giá & Kiểm duyệt (FR-RV-04):** Thêm Flyway `V2__add_review_moderation_and_edit.sql` cho `reviews` (cột `hidden`, `hidden_reason`, `updated_at`). Cho phép người đánh giá cập nhật số sao và nhận xét (`PUT /api/reviews/{id}`), phát lại sự kiện `ReviewSubmitted` để cập nhật rating projection; Admin có quyền kiểm duyệt/ẩn đánh giá (`PATCH /api/admin/reviews/{id}/moderation`) và tra cứu toàn bộ đánh giá qua `GET /api/admin/reviews`. Công khai đánh giá qua `GET /api/reviews/target/{targetId}` (tự động loại bỏ đánh giá bị ẩn).
- **Tìm kiếm nâng cao nhà cung cấp & Admin tạo hộ hồ sơ (FR-MP-09):** Bổ sung endpoint `GET /api/services/providers/search` tìm kiếm theo từ khóa (tên, mô tả, địa chỉ), điểm đánh giá tối thiểu `minRating` và danh mục `categoryId` kèm phân trang tối đa 12 hồ sơ/trang; thêm endpoint `POST /api/admin/providers` cho phép Quản trị viên khởi tạo hồ sơ nhà cung cấp ở trạng thái APPROVED ngay lập tức.
- **API Gateway:** Thêm route `/api/admin/reviews/**` tới Review Service.
- **Kiểm thử tự động:** Viết test cases toàn diện cho Identity (`forgotPasswordAndResetPasswordFlow`), Review (`userCanUpdateOwnReviewAndPublishesReviewSubmittedEvent`, `adminCanModerateReview`), Profile (`searchProvidersSupportsKeywordAndMinRating`, `adminCanCreateProviderProfileDirectly`). Toàn bộ 47/47 tests trên 10 test suites pass 100%.

## 2026-11-29 — Giai đoạn 2: Hoàn thiện đặt lịch (Chặn chồng slot, giới hạn booking mở, hủy lịch hẹn)

- **Chặn chồng khung giờ cho provider (FR-BK-04, BR-002):** Chốt quy tắc khoảng nửa mở `[scheduledAt, endAt)` với `endAt = scheduledAt + packageDurationMinutes`. Xung đột tính với các lịch hẹn ở trạng thái `REQUESTED` hoặc `ACCEPTED` của cùng provider. Thêm cột `end_at` vào bảng `bookings` qua Flyway `V5__add_booking_end_at_and_cancel_status.sql` và index `idx_bookings_provider_slot`. Kiểm tra và trả về HTTP 409 khi xung đột.
- **Giới hạn booking đang mở theo danh mục (FR-BK-05, BR-003):** Chốt định nghĩa booking đang mở gồm `REQUESTED` và `ACCEPTED`. Khách hàng chỉ được có tối đa 2 booking đang mở trong cùng danh mục dịch vụ. Đặt lần 3 bị chặn với HTTP 409. Khi booking chuyển sang `CANCELLED`, `REJECTED`, hoặc `COMPLETED`, quota được giải phóng ngay lập tức.
- **Hủy lịch hẹn và thông báo (FR-BK-06, BR-004):** Thêm trạng thái `CANCELLED` và cột `cancel_reason`. Endpoint `PATCH /api/bookings/{bookingId}/cancel` cho phép Khách hàng, Nhà cung cấp hoặc Admin hủy lịch khi chưa hoàn thành. Ghi nhận sự kiện `BookingCancelled` vào transactional outbox và gửi thông báo qua RabbitMQ tới bên còn lại.
- **Frontend History Page UI:** Cập nhật màn hình `/history` hiển thị trạng thái "Đã hủy" kèm lý do hủy, thêm nút hành động "Hủy lịch hẹn" có hộp thoại xác nhận bắt buộc nhập lý do hủy.
- **Kiểm thử tự động:** Thêm integration tests trong `BookingServiceApplicationTests` (`slotOverlapAndCategoryOpenQuotaAreEnforced`, `customerAndProviderCanCancelBookingAndReleasesQuota`) và `BookingCancelledConsumerTests`. Tổng cộng 44/44 backend tests pass 100%. Frontend typecheck & build thành công.

## 2026-11-29 — Giai đoạn 1: Sửa các phần làm dở (Lý do duyệt/từ chối hồ sơ, UI sửa hồ sơ, Endpoint Admin tra cứu booking)

- **Profile (FR-MP-07, DEC-009):** Thêm Flyway migration `V5__add_provider_rejection_reason.sql`, trường `rejectionReason` trong `ProviderProfile` entity, DTO và mapper. ADMIN duyệt/từ chối có thể nhập lý do; lý do được lưu vào DB và trả về cho provider xem. Khi provider cập nhật hồ sơ, `rejectionReason` tự động được reset về null và trạng thái chuyển về `PENDING`.
- **Thông báo duyệt hồ sơ:** Phát sự kiện `ProviderDecisionEvent` qua RabbitMQ topic `doan1.events`; `notification-service` tiêu thụ sự kiện và ghi thông báo cá nhân cho nhà cung cấp (kèm lý do nếu bị từ chối).
- **Frontend Provider Profile UI (FR-MP-06, DEC-009):** Xây dựng trang quản lý và chỉnh sửa hồ sơ nhà cung cấp tại `/provider/profile` với đầy đủ trạng thái (PENDING, APPROVED, REJECTED hiển thị lý do từ chối), chọn danh mục, địa chỉ, ảnh đại diện, mô tả và hộp thoại cảnh báo trước khi lưu (hồ sơ sẽ về PENDING sau khi sửa theo DEC-009).
- **Booking & API Gateway (FR-BK-07):** Triển khai endpoint `GET /api/admin/bookings` với phân trang (`page`, `size`) và bộ lọc theo `status`, chỉ dành cho vai trò ADMIN; khớp với route đã có trên API Gateway.
- **Kiểm thử tự động:** Bổ sung unit/integration tests cho Profile (`adminCanRejectProviderWithReasonAndUpdatingProfileClearsReason`), Booking (`adminCanListBookingsWithPaginationAndStatusFilter`) và Notification (`ProviderEventConsumerTests`). Toàn bộ 40/40 tests trên 10 test suites pass 100%. Frontend typecheck & build thành công.

## 2026-11-29 — Giai đoạn 0: Dọn nền, gỡ bỏ build artifacts và bảo mật Docker

- Thêm quy tắc ignore cho `target/`, `node_modules/`, `.next/`, `*.class` vào `.gitignore`.
- Gỡ bỏ toàn bộ thư mục `target/` đã bị commit nhầm khỏi Git tracking index bằng `git rm -r --cached`.
- Chạy `mvn test` xác minh toàn bộ backend reactor: 36/36 tests PASS trên 9 test suites thuộc 7 services + API Gateway.
- Đồng bộ số liệu kiểm thử trên toàn bộ tài liệu (`DEVELOPMENT_STATUS.md`, `PROJECT_OVERVIEW.md`, `TESTING_STRATEGY.md`).
- Bảo mật Docker Compose và cấu hình môi trường: loại bỏ `MYSQL_ALLOW_EMPTY_PASSWORD: "yes"`, chuyển toàn bộ DB credentials, API keys, RabbitMQ/Grafana secrets thành biến môi trường có thể cấu hình qua `.env`. Cập nhật đầy đủ `.env.example` và `docs/DEPLOYMENT_GUIDE.md`; xác nhận tắt mặc định demo seed / bootstrap admin.


## 2026-11-26 — Sửa UI desktop auth, catalog và đặt lịch

- Chuẩn hóa icon/form, SafeImage và autofill cho trang auth và form dùng chung.
- Catalog ẩn gói cho đến khi chọn nhà cung cấp; thêm trạng thái chọn, grid 2 cột, empty/error/loading và modal đặt lịch đầy đủ tương tác.
- Cập nhật kết quả browser tại viewport 1366×768 vào `docs/TEST_CASES.csv`; build/lint/type-check frontend pass.
- Tăng giới hạn trang provider public từ 10 lên 12 để catalog nhận đủ số lượng frontend yêu cầu.

## 2026-11-21 — Gom security-test-support vào security-common

- Chuyển `JwtTestKeys.java` vào `security-common` (`com.doan1.security.test`).
- Thêm `spring-test` (`optional=true`) vào `security-common/pom.xml`.
- Xóa dependency `security-test-support` khỏi pom của 5 service: `api-gateway`, `identity-service`, `profile-service`, `catalog-service`, `booking-service`.
- Xóa hoàn toàn module và thư mục `back-end/security-test-support/`.
- Backend giờ chỉ còn **1 module security dùng chung duy nhất**: `security-common`.

## 2026-11-21 — Loại bỏ hoàn toàn payment-service (DEC-019)

- Xóa toàn bộ thư mục `back-end/payment-service/`.
- Xóa `payment-service` khỏi `back-end/pom.xml` reactor modules.
- Xóa route `/api/payments/**` và cấu hình `paymentUrl` khỏi `api-gateway` (`GatewayRoutes.java` và `application.yml`).
- Xóa service `payment-service` khỏi `docker-compose.yml`.
- Backend rút gọn xuống 6 core business services (Identity, Profile, Catalog, Booking, Review, Notification) + API Gateway + Security modules.

## 2026-11-21 — Chạy Docker toàn stack, test RabbitMQ và chuẩn hóa credentials

- Publish cổng RabbitMQ host loopback `5672` (AMQP) và `15672` (Management UI).
- Đổi thông tin đăng nhập mặc định cho RabbitMQ và Grafana thành `admin / admin123`; cấu hình qua `.env` và template tại `.env.example`.
- Kiểm thử end-to-end RabbitMQ: gửi thành công `PackageSubmitted` và `BookingCompleted` events qua exchange `doan1.events`, `notification-service` tiêu thụ và ghi đúng vào schema `doan1_notification`.
- Toàn bộ 14 containers trong `docker-compose.yml` (Gateway, 7 services, frontend, MySQL, RabbitMQ, Jaeger, Prometheus, Grafana) đều khởi động thành công và đạt trạng thái healthy.
- Cập nhật tài liệu triển khai (`DEPLOYMENT_GUIDE.md`) khớp bảng cổng và credential mới.

## 2026-11-21 — Loại bỏ hoàn toàn marketplace-service (DEC-018)

- Xóa toàn bộ thư mục `back-end/marketplace-service/`.
- Xóa `LegacyProfileMigrationClient` khỏi `profile-service`; xóa cấu hình `services.marketplace.url` khỏi `profile-service` và `api-gateway`.
- Dọn `GatewayRoutes.java`: xóa tham số không dùng `marketplaceUrl`, đổi tên route `"marketplace"` thành `"review"`.
- Xóa `marketplace-service` khỏi `back-end/pom.xml` reactor modules.
- Xóa `marketplace-service` và toàn bộ biến môi trường/phụ thuộc liên quan khỏi `docker-compose.yml`.
- Xóa schema `doan1_marketplace` khỏi `docker/mysql/init/001-create-schemas.sql`.
- Backend rút gọn từ 8 business services xuống 7; kiến trúc trở nên trong sạch, không còn legacy migration debt.

## 2026-11-21 — Ưu tiên 2: service layer, exception handler, payment và marketplace

### notification-service — Thêm NotificationService layer
- Tạo `NotificationService` (`service/NotificationService.java`) với `forUser()`, `forAdmin()`, `savePackageNotification()`, `saveBookingNotification()`; idempotency check nằm trong service thay vì consumer.
- `NotificationController` không còn inject `NotificationRepository` trực tiếp; chuyển sang dùng `NotificationService`.
- `PackageEventConsumer` và `BookingCompletedConsumer` inject `NotificationService` thay vì repository; xóa `@Transactional` ở consumer vì transaction nằm trong service.

### review-service — Thêm @RestControllerAdvice
- Tạo `exception/ReviewExceptionHandler.java` với handler cho `ResponseStatusException` (401/403/404/409), `MethodArgumentNotValidException` (422) và `DataIntegrityViolationException` (409).
- Đảm bảo tất cả lỗi trả RFC 7807 `ProblemDetail` nhất quán với các service khác.

### payment-service — Làm rõ trạng thái skeleton (DEC-019)
- Tạo `controller/PaymentController.java`: trả `501 Not Implemented` cho `GET /api/payments/**`; mọi request đến payment đều có phản hồi rõ ràng thay vì im lặng.
- Tạo `exception/PaymentExceptionHandler.java` theo chuẩn RFC 7807.
- Quyết định: giữ trong reactor để giữ port 8084 và adapter skeleton cho đến khi payment provider được chọn.

### marketplace-service — Kế hoạch deprecate (DEC-018)
- Ghi nhận kế hoạch 6 bước deprecate trong `DECISIONS.md`; không xóa code vì migration export API vẫn cần thiết.
- Không thêm tính năng mới vào service này.

## 2026-11-21 — Gom JwtPrincipalService về security-common (DRY refactor)

- Xóa 6 bản sao `JwtPrincipalService` nằm rải rác tại package `security/` của từng service (catalog, booking, profile, review, notification, marketplace).
- Tạo class dùng chung duy nhất tại `security-common/src/main/java/com/doan1/security/JwtPrincipalService.java` với `Principal(accountId, fullName, role)` là superset của tất cả các biến thể cũ; cả hai method `authenticate()` và `requireRole()` đều có mặt.
- Cập nhật `security-common/pom.xml`: thêm `jjwt-api/impl/jackson` và `spring-boot-starter-web` (servlet API, `@Service`, `ResponseStatusException`).
- Cập nhật 8 controller file để dùng import `com.doan1.security.JwtPrincipalService` thay cho import cục bộ.
- Xóa 6 thư mục `security/` đã trống sau refactor.
- Xác minh: `mvn compile` cho 9 module bị ảnh hưởng thành công — BUILD SUCCESS, 0 lỗi.

## 2026-11-06 — Xóa tài khoản Admin khi đăng xuất

- Logout bằng refresh token hợp lệ của Admin thu hồi mọi refresh-token session của account đó và xóa account trong cùng transaction.
- Logout CUSTOMER/PROVIDER và token không hợp lệ không xóa account.
- Admin khác không bị ảnh hưởng; access JWT đã phát vẫn có hiệu lực tới khi hết TTL. Cần bootstrap lại account Admin đã đăng xuất.

## 2026-11-06 — Tách trang dịch vụ và cập nhật hồ sơ khách hàng

- Đưa danh mục dọn dẹp và sửa chữa thành hai trang riêng; trang chủ tập trung giới thiệu dịch vụ.
- Thêm thẻ hồ sơ dạng hóa đơn trong menu avatar cho khách hàng, lưu tên hiển thị, số điện thoại, địa chỉ mặc định và URL avatar HTTPS.
- Tạo hồ sơ/địa chỉ mặc định khi đăng ký khách hàng; luồng đặt lịch tự dùng địa chỉ đã lưu và chỉ yêu cầu chọn gói/thời gian hẹn.
- Giữ hồ sơ nhà cung cấp ở chế độ chỉ xem trong menu tài khoản để không làm thay đổi trạng thái duyệt.

## 2026-11-06 — Security, booking, review and observability follow-up

- Chuyển JWT sang RS256 với refresh-token rotation/revocation; BFF giữ token trong HttpOnly cookies.
- Thêm customer profile; Booking tạo từ Catalog package và lưu giá/tên/thời lượng snapshot.
- Tách Review API/data ownership khỏi Marketplace; thêm BookingCompleted/ReviewSubmitted outboxes và consumers.
- Thêm Flyway baseline/migrations cho Marketplace và Booking, Review schema riêng, và Notification BOOKING linkage.
- Cấu hình Prometheus/Grafana/Jaeger metrics/traces; centralized logs và Payment lifecycle/saga vẫn chưa triển khai.
- Sửa thiếu import validation trong `CreateBookingRequest`.
- Mở rộng Next.js BFF proxy để chuyển tiếp PUT/DELETE, khớp API profile/package và thao tác archive.
- Viết lại README ngoài thành hướng dẫn repository; tạo API external integration guide và CSV testcase kèm trạng thái/bằng chứng.
- Rà soát/cập nhật API, architecture, data ownership, service, testing, deployment và project status docs để khớp source hiện tại.
- Xác minh toàn reactor `mvn -DskipTests package` và `mvn test`: 39 tests/12 suites pass, 0 failure/error/skip. Frontend lint/typecheck/build pass sau thay đổi BFF; Compose config pass.

## 2026-11-06 — Profile, Catalog and Notification services

- Tách provider profile sang Profile; Identity có account status và Admin audit endpoint.
- Thêm Catalog package workflow, VND price validation, moderation history, optimistic versioning và Flyway.
- Thêm transactional outbox publisher/confirm cho Catalog → RabbitMQ → Notification inbox.
- Thêm frontend provider/admin package pages và in-app notification list.
- Tại giai đoạn đó Gateway dùng JWT HS256; cấu hình này sau đó được thay bằng RS256 ở mục cập nhật phía trên. Thêm API keys riêng theo integration.
- Cập nhật service/API/database/architecture docs; ghi rõ Review service, RS256, refresh/revoke, Booking/Payment events, saga và runtime Compose còn thiếu.
- Xác minh Maven reactor: 32 tests/10 suites pass; frontend lint/typecheck/build và Compose config pass.

## 2026-11-06 — Sắp xếp source theo feature/domain

- Tách request/response DTO, entity, enum, mapper và lớp nghiệp vụ trong Identity, Marketplace, Booking.
- Chuyển màn hình Next.js vào `features/` và thành phần dùng chung vào `shared/components/`.
- Giữ nguyên API, schema, hành vi nghiệp vụ và ranh giới microservice; đồng bộ tài liệu cấu trúc/status.
- Xác minh Maven 16 tests, frontend lint, typecheck và production build đều pass.

## 2026-11-06 — Kiểm kê cấu trúc và đồng bộ implementation status

- Thêm tài liệu cấu trúc source, ranh giới deployable và ownership; cây source hiện nằm trong [README](../README.md), ownership ở [ARCHITECTURE](./ARCHITECTURE.md).
- Làm rõ repository hiện dùng Next.js + Spring Boot microservices, không phải Angular + modular monolith trong sơ đồ tham khảo.
- Đối chiếu lại Marketplace: offering CRUD/API/schema/UI được giữ ở trạng thái yêu cầu chưa triển khai vì không có trong source hiện tại; cập nhật API, database và frontend docs để không mô tả endpoint giả là API hoạt động.
- Không di chuyển source code hoặc thay đổi runtime behavior.

## 2026-11-05 — Provider tự cập nhật hồ sơ có duyệt lại

- Thêm `PUT /api/provider/profile`, xác thực role và ownership bằng account ID trong JWT.
- Mỗi lần cập nhật chuyển hồ sơ sang `PENDING`, ẩn khỏi public cho tới khi Admin duyệt lại.
- Bổ sung kiểm thử ownership, ẩn hồ sơ và hiển thị lại sau duyệt.

## 2026-11-26 — Xóa cấu hình CORS cố định khỏi API Gateway

- Gỡ `GatewayCorsConfiguration` và các kiểm thử preflight cố định theo origin `localhost:4200`.
- CORS không còn được cấu hình trong application; môi trường triển khai phải cấu hình tại reverse proxy hoặc tầng phù hợp nếu cần browser gọi Gateway trực tiếp.

## 2026-11-26 — Thêm timeout cho HTTP liên service

- Booking đặt 2 giây connect timeout và 3 giây read timeout khi gọi Catalog/Profile.
- Review đặt 2 giây connect timeout và 3 giây read timeout khi gọi Booking.
- Profile đặt 2 giây connect timeout và 3 giây read timeout khi gọi Identity.

## 2026-11-26 — Tăng cường bảo mật và độ tin cậy backend

- Gateway chặn sai role theo prefix `/api/admin/**`, `/api/provider/**`, `/api/customer/**`; giới hạn `/api/auth/**` và thêm security headers.
- Admin logout chỉ thu hồi refresh session, không xóa tài khoản admin.
- Booking thêm optimistic locking, exception handler thống nhất, index trạng thái/thời gian và kiểm tra trùng gói/thời gian.
- Booking, Review và Notification thêm phân trang với `page`/`size`, giới hạn tối đa 100.
- Booking, Review và Catalog tự gỡ outbox in-flight quá 30 giây để scheduler thử lại.
- Thêm GitHub Actions chạy toàn bộ Maven test.

## 2026-11-26 — Nền giao diện frontend và xác nhận thao tác

- Thêm design tokens Tailwind, shared UI `Button`, `Badge`, `Dialog`, `ConfirmDialog`, `Toast`, `Skeleton` và `EmptyState`.
- Cài `lucide-react`; thay Unicode/icon ký tự bằng icon đồng bộ ở trang chủ và header.
- Thêm `SessionProvider` để tái sử dụng dữ liệu `/me`, header theo vai trò và menu di động.
- Thêm xác nhận cho ngừng gói, duyệt/từ chối gói và hồ sơ, cập nhật lịch hẹn và gửi đánh giá.
- Đặt lịch bổ sung địa chỉ thực hiện và mô tả công việc, rồi hiển thị tóm tắt trước khi gửi.
- Thêm route tài khoản rút gọn, build production, lint và typecheck frontend PASS.

## 2026-11-26 — Thiết kế lại desktop cho trang đăng nhập/đăng ký

- Thêm `AuthLayout`, `Container`, `FormField`, `Input` và `RoleCard` dùng chung.
- Chuyển `/register` và `/login` sang bố cục hai cột 50/50 toàn viewport.
- Panel xanh đậm sát mép phải; thêm header auth tối giản, 3 lợi ích và trust strip.
- Chuẩn hóa input icon bên trong, role card hai trạng thái, validate theo trường, CTA full width và trạng thái loading.
- Giữ nguyên API, route, field submit và logic auth hiện có.

## 2026-11-04 — Tài liệu khởi tạo

- Ghi nhận repository rỗng ở các thư mục backend/frontend/docs/skill.
- Tạo baseline requirements, domain proposal, kiến trúc, security, testing, deployment và roadmap.
- Làm rõ Admin là vai trò/portal; thao tác thuộc domain sở hữu dữ liệu, không mặc định có `admin-service`.
- Mọi ranh giới và chức năng chưa được xác nhận đều được giữ ở trạng thái đề xuất/mở.

## 2026-11-04 — Chốt domain và MVP khởi đầu

- Chốt microservices Identity & Access, Marketplace, Booking, Payment và API Gateway; không tạo `admin-service`.
- Chốt auth/role, quy trình duyệt provider, booking, Admin operations, review hai chiều và Payment adapter đa-provider.
- Ghi nhận slot overlap, repeat booking quota theo category và Admin review cho lần đặt lặp.
- Chốt Admin Portal JWT + role; API key chỉ cho server-to-server.

## 2026-11-04 — Phase 1 skeleton

- Tạo Maven reactor cho API Gateway, Identity, Marketplace, Booking và Payment.
- Tạo health/config và Spring Boot context tests; thêm Payment provider adapter registry skeleton.
- Scaffold Next.js/TypeScript/Tailwind và landing page tiếng Việt.
- Build/test backend và frontend đều pass; Docker deployment chưa kiểm tra vì Docker daemon không chạy.

## 2026-11-04 — Identity, marketplace và booking flows (MVP một phần)

- Thêm Identity registration/login bằng email hoặc phone, BCrypt, JWT và tùy chọn bootstrap Admin.
- Thêm Marketplace provider profiles, moderation, public provider list/detail, review hai chiều và rating.
- Thêm Booking create/history/state transitions; xác minh provider/review qua các API nội bộ có service key.
- Thêm Next.js auth, provider browsing/approval, booking/history/review, HttpOnly-cookie BFF.
- Loại identity account ID khỏi public provider DTO; chỉ cấp trong DTO nội bộ cần thiết cho Booking.
- Cập nhật API/DB/service docs; xác minh full backend reactor 11 tests, frontend lint/typecheck/build.
- Chưa xác minh MySQL thật hoặc browser E2E; slot/quota policies và payment API vẫn chưa triển khai.

## 2026-11-04 — Sắp xếp package Java và kiểm thử MySQL trong Docker

- Chuyển controller, DTO, model, repository, security, service, client, config và exception vào package trách nhiệm trong các module liên quan; giữ application entry points ở package gốc.
- Tách request/response DTO của Booking khỏi controller/client; giữ test trong `src/test/java` theo Maven.
- Xác minh full Maven reactor: 11 tests pass và package pass.
- Chạy MySQL 8.0 tạm trong Docker, khởi động Identity/Marketplace/Booking/Gateway và xác minh luồng provider-booking-review qua Gateway cùng dữ liệu trong ba schema; container được dọn sau test.

## 2026-11-04 — Docker Compose chạy toàn bộ stack local

- Thêm một lệnh `docker compose up --build` để build/chạy frontend, Gateway, bốn business services và MySQL với schema riêng.
- Thêm health checks, thứ tự khởi động, seed provider demo và persistent MySQL volume.
- Publish các cổng app chỉ trên `127.0.0.1`; giữ MySQL trong network nội bộ.
- Xác minh toàn bộ 7 container healthy, frontend/BFF HTTP 200 và provider demo truy cập qua Gateway.

## 2026-11-04 — Hiển thị lỗi validation đăng ký

- Sửa phone/username pattern cho chuẩn regex `v` của trình duyệt; invalid input nhận lỗi tiếng Việt ngay tại trường.
- Identity trả lỗi validation theo từng field và `detail`; chuẩn hóa lỗi nghiệp vụ để BFF không phải hiện thông báo chung.
- Thêm regression tests cho invalid fields và giới hạn 72 byte BCrypt.
