# Chiến lược kiểm thử

## Trạng thái

### Lượt kiểm tra 53 ca ngày 30/12/2026

Đã xác minh cả 53 ca còn lại. Trong đó 45 ca đạt theo tiêu chí ban đầu, 5 ca giao diện đạt theo tiêu chí cập nhật và 3 ca Pact, R2 đạt ở lượt cuối. [Sổ kiểm thử](./TEST_CASES.csv) có **213/213 ca đạt**. Xem [báo cáo 53 ca](./VERIFICATION_53_2026-12-30.html) để đối chiếu bằng chứng.

Maven verify với profile `pact` đạt 360/360 trên 9 mô-đun. Sau khi bổ sung một kiểm thử cho mã lỗi recovery, lượt verify riêng của Common và Backup đạt 194/194 (43 và 151). Hai lượt có kiểm thử trùng nhau. Vitest ở lượt giao diện trước đạt 196/196 trên 34 tệp. ESLint cho hai tệp định tuyến, typecheck và bản dựng production đều đạt.

Dùng Compose riêng, khóa và tài khoản thử, MySQL 8.0.46 mới, RabbitMQ và Mailpit. Chạy Chromium trên Next.js dev và bản production. Không cộng số kiểm thử tự động hay hai bài khôi phục CLI vào tổng số ca trong sổ. Dùng Cloudflare R2 thật với dữ liệu mẫu trong tiền tố thử riêng. Khóa đọc khôi phục vẫn trùng khóa ghi. Chưa chứng minh phân quyền chỉ đọc độc lập tại Cloudflare.

MAN-016, MAN-018, MAN-024, MAN-027 và MAN-030 được đối chiếu lại theo BK-006, DEC-009, thiết kế ngày 26/12 và kiểm thử Header. Báo cáo lưu tiêu chí cũ cạnh bằng chứng của phiên bản hiện hành.

### Lượt kiểm tra trước đó

Ngày 30/12/2026 đã kiểm tra lại [quyền tệp và kết quả Compare](./BACKUP_HANDOVER.md#kiểm-tra-lại-ngày-30122026) cùng [ô điện thoại nhà cung cấp](./WEB_VERIFICATION_2026-12-29.html#phone-retest). Chạy `mvn.cmd -o -f back-end/pom.xml "-Djacoco.append=false" verify` đạt 344/344, gồm kiểm thử chống trùng thông báo NT-001. Chạy `npm.cmd --prefix front-end test -- --reporter=dot --maxWorkers=3 --testTimeout=20000` đạt 193/193. Hai bộ kiểm thử giao diện liên quan có 38 ca, trong đó 5 ca phát hiện lỗi trên mã cũ. Kiểm thử quyền tệp Docker có lệnh chạy riêng trong biên bản Backup.

[Biên bản ngày 29/12/2026](./WEB_VERIFICATION_2026-12-29.html) ghi lại thao tác trên Chromium có cửa sổ với frontend, Gateway, các dịch vụ, MySQL và RabbitMQ thật trong Compose cách ly. Hồ sơ nhà cung cấp ban đầu được tạo bằng API, email xác thực đi vào Mailpit. Lượt đầu đạt 18/22 ca web và 4/4 ca Gateway. Lượt kiểm tra riêng sau sửa đạt cả 4 ca web từng lỗi. [Lượt trước khi sửa WEB-06](./WEB_VERIFICATION_2026-12-29.html#previous-run) có 25 ca đạt ngay và một ca phải thử lại. [Lượt sau sửa](./WEB_VERIFICATION_2026-12-29.html#current) đạt cả 22 ca web và 4 ca Gateway trên dữ liệu mới.

[Kiểm tra riêng WEB-06](./WEB_VERIFICATION_2026-12-29.html#diagnosis) bằng cách nhập tên gói trong lúc tải danh mục, so sánh mã trên ô chọn với mã trong yêu cầu tạo nháp. Chỉ ở loạt thử riêng, Playwright điều chỉnh thời điểm chuyển phản hồi thật tới trang. Lỗi 400 xuất hiện ở lần thứ 12 trên mã cũ. Mã mới đạt 24/24 lần. Các lần thử này được tính riêng với 26 ca.

Kết quả Maven, Vitest và ca Playwright mô phỏng phản hồi 409 được ghi riêng trong [nhật ký lượt kiểm tra riêng](./WEB_VERIFICATION_2026-12-29.html#new-trace).

Ngày 28/12/2026 đã [kiểm thử thủ công Backup](./BACKUP_HANDOVER.md#kiểm-thử-thủ-công-ngày-28122026) bằng giao diện Admin, Gateway, Identity, Mailpit và MySQL cô lập. Đánh dấu `FAIL` khi đã thực hiện nhưng kết quả trái với điều kiện mong đợi. Phân biệt bằng chứng chạy trên kho HTTPS mô phỏng và ca yêu cầu Cloudflare R2 thật.

Kịch bản chi tiết và trạng thái gần nhất nằm trong [TEST_CASES.csv](./TEST_CASES.csv). `PASS` chỉ dành cho testcase được chạy và có test report; `NOT_RUN` nghĩa là chưa có bằng chứng thực thi; `NOT_IMPLEMENTED` dùng cho hành vi chưa có implementation. Không coi cấu hình, route, build hoặc test context-load là bằng chứng E2E.

Ngày 2026-11-29 full Maven reactor đã pass: 36 tests/9 suites trên toàn bộ modules, không failure/error/skip. [TEST_CASES.csv](./TEST_CASES.csv) có 92 test cases: 48 `PASS`, 12 `NOT_RUN`, 4 `NOT_IMPLEMENTED`, 28 `PLANNED`. Frontend lint/typecheck/build pass; Compose config cũng đã pass; full runtime Compose, các luồng browser E2E mới, production MySQL migration rehearsal và Pact suite chưa được xác minh. Xem [CSV testcase](./TEST_CASES.csv) để tra trạng thái từng case và bằng chứng.

Ngày 2026-12-16, Playwright full-stack pass 1/1 trên Compose thật: MySQL, RabbitMQ, Gateway, frontend và các service đều healthy; customer đăng ký, xác thực OTP qua Mailpit, đăng nhập và tạo booking được xác nhận trong lịch sử. Test setup provider/package bằng API của service sở hữu. Các container trong lần chạy này không bị OOM-kill.

Sau khi tăng page limit provider lên 12, `ProfileServiceApplicationTests` chạy riêng qua Maven Docker đạt 7 tests, không failure/error/skip; testcase mới xác nhận `limit=12` trả đủ 12 phần tử và giới hạn `limit=99` về 12. Đây là kiểm thử service/API, không thay thế browser E2E.

Sau thay đổi Admin logout, `IdentityServiceApplicationTests` chạy qua Maven Docker đạt 9 tests, không failure/error/skip; không có browser E2E mới cho luồng xóa account Admin.

## Tầng kiểm thử

1. **Unit:** validators, state transitions, mapping và outbox publisher/consumer behavior.
2. **Service integration:** Spring context, H2 persistence, API authorization/ownership, schema startup.
3. **Kiểm thử hợp đồng** dùng Pact JVM giữa Booking và Catalog. `CatalogClientContractTests` vẫn kiểm tra riêng cách client xử lý phản hồi sai.
4. **Frontend checks:** lint, TypeScript typecheck, Vitest unit/component tests và production build.
5. **E2E/runtime:** `npm run test:e2e` dùng mock Gateway/API để kiểm tra UI độc lập. Kịch bản backend thật được tách riêng bằng `npm run test:e2e:full`, chạy với frontend, Gateway, các service, MySQL, RabbitMQ và Mailpit từ Compose; CI chỉ chạy job này khi `workflow_dispatch`.

### Pact giữa Booking và Catalog

Chạy từ thư mục gốc, dùng Maven tuần tự để Booking sinh hợp đồng trước khi Catalog xác minh.

```powershell
mvn.cmd -B -ntp -f back-end/pom.xml -Ppact -pl booking-service,catalog-service -am "-Dtest=*PactTests" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dpact.writer.overwrite=true" test
```

- [Consumer](../back-end/booking-service/src/pact/java/com/doan1/booking/client/CatalogConsumerPactTests.java) dùng `CatalogClient` thật với máy chủ giả của Pact. Ba tương tác gồm gói đã duyệt trả 200, gói không có trả 404 và danh mục công khai trả 200. Booking đổi lỗi gói không có thành HTTP 400.
- [Provider](../back-end/catalog-service/src/pact/java/com/doan1/catalog/CatalogProviderPactTests.java) dùng tệp `back-end/booking-service/target/pacts/booking-service-catalog-service.json`. Catalog mở cổng ngẫu nhiên trên loopback và dùng H2 cùng Flyway. Hai bên chỉ dùng khóa kiểm thử. Không cần Pact Broker hay MySQL của ứng dụng.
- Kết quả hợp lệ khi cả hai lớp đều chạy 3 kiểm thử, không lỗi, không bỏ qua. Tham số `surefire.failIfNoSpecifiedTests=false` cho phép mô-đun Common không chứa Pact đi qua bộ lọc. Kiểm tra báo cáo của hai lớp trong `target/surefire-reports` từng mô-đun.
- Để chạy cả bộ backend, dùng `mvn.cmd -B -ntp -f back-end/pom.xml -Ppact "-Dpact.writer.overwrite=true" "-Djacoco.append=false" verify`. Khi tắt profile, các mô-đun dùng bộ kiểm thử mặc định.
- Tham khảo [Pact JVM cho consumer](https://docs.pact.io/implementation_guides/jvm/consumer/junit5) và [Pact JVM cho provider](https://docs.pact.io/implementation_guides/jvm/provider/junit5).

### Ranh giới backend

`ServiceBoundaryTests` trong `common` dùng trình phân tích cú pháp của JDK để duyệt import và tên lớp có đường dẫn đầy đủ trong 9 module. Chạy riêng bằng `mvn -f back-end/pom.xml -pl common -Dtest=ServiceBoundaryTests test`.

- Chặn phụ thuộc trực tiếp vào mã nguồn của service khác và sử dụng tiện ích JWT dành cho test trong production.
- Controller không truy cập trực tiếp repository, entity hay HTTP client. Tầng service nghiệp vụ không nhập Spring Web, Servlet, controller hay HTTP client cụ thể. Backup có phạm vi vận hành riêng.
- Entity, enum và port không phụ thuộc Spring hoặc các lớp service, controller, client, repository. Test này không kiểm tra SQL động, cấu hình runtime hoặc quyền truy cập database.

`NotificationPersistenceTests` kiểm tra lưu thông báo danh mục và thời điểm gửi qua kênh tùy chọn. `ProviderSuspensionTests` kiểm tra sự kiện đánh giá lặp hoặc đảo thứ tự. Hai lớp `*ProjectionMigrationTests` chạy SQL nâng cấp cột trên bảng tối thiểu trong H2 chế độ MySQL.

## Chạy kiểm thử

Các lệnh và prerequisites nằm trong [Hướng dẫn phát triển](./DEVELOPMENT_GUIDE.md). Backend tests chạy qua Maven reactor với H2; test report được lưu dưới `back-end/<module>/target/surefire-reports/`. Frontend gates là npm lint/typecheck/build. Container build cần Docker Desktop; không dùng `install` thay cho `test` để khẳng định testcase pass.

### Kiểm tra nâng cấp và đối soát rating bằng Docker

Chạy tại thư mục gốc bằng Python 3, JDK 21 trở lên và Docker Engine Linux cục bộ. Đóng gói lại Profile, Review và Notification nếu đã sửa mã nguồn. Bộ test dùng các thư viện trong JAR hiện có.

```powershell
mvn -f back-end/pom.xml -pl profile-service,review-service,notification-service -am -DskipTests package
python scripts/test-rating-integration.py 2>&1 | Tee-Object -FilePath target/rating-docker-it.log
```

Tùy chọn `--check` chỉ kiểm tra SQL trong JAR, biên dịch chương trình kiểm thử và thử JWT tạm. Lượt tích hợp đầy đủ tạo mạng Docker nội bộ có tên ngẫu nhiên, MySQL 8.0.46, RabbitMQ 3.13.7 Management, ba service và một container kiểm thử dùng Java 21. Không đọc `.env`, không công bố cổng, không gắn thư mục hay volume cũ. Nếu máy chưa có image cần thiết thì Docker sẽ tải về.

- Flyway dựng Profile V9 và Notification V2 rồi nạp dữ liệu giả lập. Các service tự nâng lên V10 và V3. Kiểm tra dữ liệu cũ, độ dài cột, trạng thái ẩn, lịch sử Flyway, validate và migrate lần hai.
- Đối soát 201 đánh giá trên hai trang, dự kiến xử lý 200 và bỏ qua một hồ sơ không tồn tại. Kiểm tra quyền Admin, chạy lặp lại, sửa điểm, ẩn, hiện và phát lại sự kiện cũ.
- Duyệt và từ chối danh mục qua API Profile. Kiểm tra xác nhận từ RabbitMQ, số thông báo sau khi phát lại và hai hàng đợi lỗi liên quan.

Chỉ công nhận lượt chạy có dòng `PASS Docker rating integration` và mã thoát 0. Script dọn theo ID tài nguyên vừa tạo trong `finally` và kiểm tra phần còn sót. Nếu bị ngắt đột ngột, dùng nhãn `doan1.rating-it` với tên mạng của lượt chạy để xác định đúng tài nguyên.

### Playwright với backend thật

Kịch bản full-stack cần Docker Compose với profile `mail`, JWT key hợp lệ và Bootstrap Admin đã bật. Cấu hình `BOOTSTRAP_ADMIN_EMAIL`/`BOOTSTRAP_ADMIN_PASSWORD` trong `.env`, rồi đặt cùng giá trị vào `E2E_ADMIN_EMAIL`/`E2E_ADMIN_PASSWORD` trước khi chạy test. Trên Windows PowerShell:

```powershell
docker compose --profile mail up --build -d frontend mailpit
Set-Location front-end
$env:E2E_ADMIN_EMAIL = "e2e-admin@example.com"
$env:E2E_ADMIN_PASSWORD = "<mật khẩu Bootstrap Admin trong .env>"
npm run test:e2e:full
```

Test tạo provider và package được duyệt qua API sở hữu tương ứng; phần browser đăng ký customer, lấy mã xác thực từ Mailpit, đăng xuất/đăng nhập lại và gửi booking qua frontend BFF/Gateway, sau đó xác nhận booking đã lưu qua lịch sử khách hàng. Dừng stack bằng `docker compose --profile mail down` từ thư mục gốc. Test mock mặc định không chạy thư mục `e2e/full/`.

## Coverage

Ngày 2026-12-20, kiểm tra lại surefire XML reports trên máy ghi nhận reactor backend **169 tests pass** (0 failure/error/skip trên 54 test classes, 9 module: `api-gateway` 16, `backup-service` 27, `booking-service` 10, `catalog-service` 12, `common` 30, `identity-service` 24, `notification-service` 15, `profile-service` 29, `review-service` 6). Frontend chạy trực tiếp `npm --prefix front-end test -- --run` đạt **121/121 Vitest tests** trên **29 test files**. Backup focused tests gồm buffer vòng đệm, so sánh/masking, SHA256, decoder output nhị phân và controller authorization. Compose config đã pass.

Runtime Compose ngày 2026-12-19: API Gateway, Backup, Identity, Profile, Catalog, Booking, Review, Notification, Frontend, MySQL, RabbitMQ và MySQL recovery đều healthy. Không token trả 401; Admin logs trả 200 với `Cache-Control: no-store`; schema injection trả 400; schema lạ trả 404. Recovery đang trống, vì vậy so sánh thực tế chưa nạp dữ liệu và trả 503 như cổng chưa sẵn sàng dữ liệu.

Screenshot Playwright đã chạy 1/1 suite, tạo 17 ảnh trong `docs/screenshots/` cho auth, customer, provider và Admin. Đã thêm `admin-backups-375.png` và `admin-backups-768.png`; browser thực tế đã quan sát trang login và các tab Backup ở desktop.

Bản chạy clean backend ngày 2026-12-19 đạt 155 tests, `BUILD SUCCESS` trên reactor. Frontend Vitest đạt 110 tests, lint và typecheck pass sau khi gỡ UI restore primary và đổi tên CSS module.

JaCoCo tạo báo cáo HTML/XML cho từng module trong `target/site/jacoco/`; CI lưu báo cáo cùng Surefire reports dưới dạng artifact. Reactor hiện tại gồm module `common` và 8 service/gateway. Gate yêu cầu kiểm thử đầy đủ qua `mvn clean test`.

## Coverage cần có

- Identity: register/login/validation, role, refresh rotation, revoke/replay.
- Gateway: JWT edge validation, protected paths, CORS allow/deny.
- Profile/Catalog: ownership, approval visibility, account/provider eligibility, input validation, idempotent rating projection.
- Booking: package verification/snapshot, history privacy, assigned provider transitions, review eligibility, repeat quota/Admin hold/approve/reject and Admin-only prior-booking context.
- Review/Notification: eligibility, duplicate prevention, outbox publishing/consumer idempotency.
- Payment: không áp dụng; `payment-service` đã bị loại bỏ (DEC-019).
- Database/infrastructure: Flyway upgrades trên MySQL backup, RabbitMQ runtime delivery, Compose health, OTEL/Prometheus/Grafana runtime.
- Client integration: API contract regression và browser flow package → booking → completion → review/notification.

Slot-overlap/repeat-booking Admin review đã có implementation tests; giữ trạng thái `NOT_RUN` cho các test mới tới khi Maven chạy thành công và có report. Payment và production observability vẫn `NOT_IMPLEMENTED` hoặc `NOT_RUN` đến khi có implementation/evidence tương ứng.
