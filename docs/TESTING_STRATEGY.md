# Chiến lược kiểm thử

## Trạng thái

Kịch bản chi tiết và trạng thái gần nhất nằm trong [TEST_CASES.csv](./TEST_CASES.csv). `PASS` chỉ dành cho testcase được chạy và có test report; `NOT_RUN` nghĩa là chưa có bằng chứng thực thi; `NOT_IMPLEMENTED` dùng cho hành vi chưa có implementation. Không coi cấu hình, route, build hoặc test context-load là bằng chứng E2E.

Ngày 2026-11-29 full Maven reactor đã pass: 36 tests/9 suites trên toàn bộ modules, không failure/error/skip. [TEST_CASES.csv](./TEST_CASES.csv) có 92 test cases: 48 `PASS`, 12 `NOT_RUN`, 4 `NOT_IMPLEMENTED`, 28 `PLANNED`. Frontend lint/typecheck/build pass; Compose config cũng đã pass; full runtime Compose, các luồng browser E2E mới, production MySQL migration rehearsal và Pact suite chưa được xác minh. Xem [CSV testcase](./TEST_CASES.csv) để tra trạng thái từng case và bằng chứng.

Sau khi tăng page limit provider lên 12, `ProfileServiceApplicationTests` chạy riêng qua Maven Docker đạt 7 tests, không failure/error/skip; testcase mới xác nhận `limit=12` trả đủ 12 phần tử và giới hạn `limit=99` về 12. Đây là kiểm thử service/API, không thay thế browser E2E.

Sau thay đổi Admin logout, `IdentityServiceApplicationTests` chạy qua Maven Docker đạt 9 tests, không failure/error/skip; không có browser E2E mới cho luồng xóa account Admin.

## Tầng kiểm thử

1. **Unit:** validators, state transitions, mapping và outbox publisher/consumer behavior.
2. **Service integration:** Spring context, H2 persistence, API authorization/ownership, schema startup.
3. **Contract-style:** DTO/client interaction ở ranh giới service. `CatalogClientContractTests` là contract test viết và duy trì thủ công, không phải Pact provider/consumer suite; Pact đã được hoãn.
4. **Frontend checks:** lint, TypeScript typecheck và production build; chưa có frontend unit/component test suite.
5. **E2E/runtime:** Compose/MySQL thật, Gateway xuyên services, browser flows; hiện chưa có bằng chứng E2E mới.

## Chạy kiểm thử

Các lệnh và prerequisites nằm trong [Hướng dẫn phát triển](./DEVELOPMENT_GUIDE.md). Backend tests chạy qua Maven reactor với H2; test report được lưu dưới `back-end/<module>/target/surefire-reports/`. Frontend gates là npm lint/typecheck/build. Container build cần Docker Desktop; không dùng `install` thay cho `test` để khẳng định testcase pass.

## Coverage

JaCoCo tạo báo cáo HTML/XML cho từng module trong `target/site/jacoco/`; CI lưu báo cáo cùng Surefire reports dưới dạng artifact. Baseline `mvn -q clean verify` ngày 2026-12-16: 120 tests, không failure/error/skip; line coverage gộp 60.6% (2,191/3,614 dòng) trên 10 module có test. Gate hiện yêu cầu tối thiểu 10% line coverage cho mỗi module được đo; `api-common`, `common-client` và `security-common` chưa có test nên chưa áp dụng gate cho ba module này.

## Coverage cần có

- Identity: register/login/validation, role, refresh rotation, revoke/replay.
- Gateway: JWT edge validation, protected paths, CORS allow/deny.
- Profile/Catalog: ownership, approval visibility, account/provider eligibility, input validation, idempotent rating projection.
- Booking: package verification/snapshot, history privacy, assigned provider transitions, review eligibility, repeat quota/Admin hold/approve/reject and Admin-only prior-booking context.
- Review/Notification: eligibility, duplicate prevention, outbox publishing/consumer idempotency.
- Payment: adapter registry smoke test; lifecycle/webhook/saga tests chưa áp dụng vì Payment lifecycle được hoãn.
- Database/infrastructure: Flyway upgrades trên MySQL backup, RabbitMQ runtime delivery, Compose health, OTEL/Prometheus/Grafana runtime.
- Client integration: API contract regression và browser flow package → booking → completion → review/notification.

Slot-overlap/repeat-booking Admin review đã có implementation tests; giữ trạng thái `NOT_RUN` cho các test mới tới khi Maven chạy thành công và có report. Payment, Pact và production observability vẫn `NOT_IMPLEMENTED` hoặc `NOT_RUN` đến khi có implementation/evidence tương ứng.
