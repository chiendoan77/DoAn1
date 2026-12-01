# G9 — Tổng kết đã làm và chưa làm

## Đã làm

- G7: thêm Vitest, test auth/UI/booking, Playwright booking E2E, k6 smoke/load scripts và tích hợp CI.
- G8: thêm Playwright screenshot capture spec và mục lục; đã tạo đủ 7 ảnh cho trang chủ, danh mục, đăng ký, đăng nhập, booking modal, màn hình ADMIN và hộp thoại duyệt.
- Commit G7 được tạo riêng; phần G8/G9 được giữ ở working tree để không trộn phạm vi.
- Rà soát FE/BE: tìm kiếm provider dùng API server-side với phân trang, rating và sort; tải gói theo provider đã chọn; thêm trang Admin quản lý trạng thái tài khoản và tra cứu/lọc/review booking lặp.
- Bổ sung form quên/đặt lại mật khẩu, email reset SMTP configurable; không trả reset token trong API response. Admin logout giữ tài khoản và thu hồi session theo quyết định DEC-020.
- Sửa tài liệu API/trạng thái lệch source và số liệu test case; bỏ nội dung notification khỏi log khi email placeholder bật.
- Frontend audit checks: typecheck, lint và Vitest đều pass; sau G2 Vitest 38/38 trên 9 test files, gồm Admin reviews, provider suspension/create form và xử lý validation theo trường. BFF đồng bộ refresh-token rotation cho các request 401 đồng thời.
- Playwright booking-flow E2E hiện báo test body 1/1 với API mock; Playwright/Next dev server không thoát sau test, phải ngắt tiến trình teardown nên chưa xác nhận command exit sạch.
- G5: backend Maven 62/62 pass; frontend lint/typecheck, Vitest 42/42, production build và screenshot capture 1/1 pass. Bộ screenshot hiện có 13 ảnh.
- G5: Compose profile `mail` build và chạy thành công trên project cô lập; 14 containers chạy, mọi container có healthcheck đều healthy. Gateway health, frontend và Mailpit trả HTTP 200. Luồng business Review/Booking/Notification đã được chạy trên stack cô lập trước đó và ghi tại MAN-038.
- Admin review moderation, provider suspension/create UI, protected route proxy, loading/error states và ảnh chụp trang đã được triển khai; chi tiết xác minh nằm trong `docs/TEST_CASES.csv`.
- Tìm kiếm theo rating/sort đã nối với API và backend integration test pass.

## Chưa làm hoặc chưa xác minh

- Booking E2E dùng API mock; assertion báo pass nhưng runner bị ngắt ở teardown, chưa xác nhận exit sạch hoặc tích hợp backend thật.
- k6 production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, 0 lỗi HTTP, p95 82 ms với tối đa 5 VU trên Next.js dev server. Scripts chỉ đo response trang web, không tạo booking ghi dữ liệu.
- CI đã được cấu hình tự chạy k6 smoke trên production build frontend sau khi build trong pipeline push/PR.
- Playwright Chromium E2E: test body báo pass nhưng runner không thoát sạch khi teardown; case vẫn `NOT_RUN`, không tính là E2E đã xác minh.
- Backend Maven reactor mới nhất: BUILD SUCCESS, 62/62 tests pass trên 7 module có test (Gateway 7, Identity 13, Profile 12, Catalog 7, Review 4, Booking 7, Notification 12). Email reset và Notification SMTP đã được xác minh với Mailpit; SMTP thật/Gmail chưa cấu hình. Production build frontend đã pass.
- Đã chốt và triển khai DEC-007: booking thứ hai cùng customer/category có status PENDING_ADMIN_REVIEW và giữ quota/slot; Admin approve để chuyển REQUESTED hoặc reject; booking thứ ba bị chặn. Complaint workflow/context riêng và timezone/boundaries vẫn mở.
- Chưa có baseline tải/capacity production hay số liệu các API backend booking; kết quả dev server không dùng để kết luận sức tải production.
- Payment lifecycle/saga, push/SMS, centralized logs, reschedule và status history vẫn ngoài phạm vi các nhóm G7–G9 này.
