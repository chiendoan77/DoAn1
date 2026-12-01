# G9 — Tổng kết đã làm và chưa làm

## Đã làm

- G7: thêm Vitest, test auth/UI/booking, Playwright booking E2E, k6 smoke/load scripts và tích hợp CI.
- G8: thêm Playwright screenshot capture spec và mục lục; đã tạo đủ 7 ảnh cho trang chủ, danh mục, đăng ký, đăng nhập, booking modal, màn hình ADMIN và hộp thoại duyệt.
- Commit G7 được tạo riêng; phần G8/G9 được giữ ở working tree để không trộn phạm vi.
- Rà soát FE/BE: tìm kiếm provider dùng API server-side với phân trang, rating và sort; tải gói theo provider đã chọn; thêm trang Admin quản lý trạng thái tài khoản và tra cứu/lọc/review booking lặp.
- Bổ sung form quên/đặt lại mật khẩu, email reset SMTP configurable; không trả reset token trong API response. Admin logout giữ tài khoản và thu hồi session theo quyết định DEC-020.
- Sửa tài liệu API/trạng thái lệch source và số liệu test case; bỏ nội dung notification khỏi log khi email placeholder bật.
- Frontend audit checks: typecheck, lint và Vitest đều pass; sau G2 Vitest 38/38 trên 9 test files, gồm Admin reviews, provider suspension/create form và xử lý validation theo trường. BFF đồng bộ refresh-token rotation cho các request 401 đồng thời.
- Playwright E2E chạy 2/2 pass và thoát sạch ở local lẫn `CI=true`; booking test vẫn dùng API mock, chưa phải browser-to-backend integration.
- G5: backend Maven 62/62 pass; frontend lint/typecheck, Vitest 42/42, production build, Playwright E2E 2/2 và screenshot capture 1/1 pass. Bộ screenshot hiện có 13 ảnh.
- G5: Compose profile `mail` build và chạy thành công trên project cô lập; 14 containers chạy, mọi container có healthcheck đều healthy. Gateway health, frontend và Mailpit trả HTTP 200. Password-reset qua email Mailpit, reset/login và token one-time đều pass; luồng business Review/Booking/Notification ghi tại MAN-038.
- Admin review moderation, provider suspension/create UI, protected route proxy, loading/error states và ảnh chụp trang đã được triển khai; chi tiết xác minh nằm trong `docs/TEST_CASES.csv`.
- Tìm kiếm theo rating/sort đã nối với API và backend integration test pass.

## Chưa làm hoặc chưa xác minh

- Booking E2E dùng API mock; test backend integration trực tiếp từ browser chưa chạy.
- k6 production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, 0 lỗi HTTP, p95 82 ms với tối đa 5 VU trên Next.js dev server. Scripts chỉ đo response trang web, không tạo booking ghi dữ liệu.
- CI đã được cấu hình tự chạy k6 smoke trên production build frontend sau khi build trong pipeline push/PR.
- Backend Maven reactor mới nhất: BUILD SUCCESS, 62/62 tests pass trên 7 module có test (Gateway 7, Identity 13, Profile 12, Catalog 7, Review 4, Booking 7, Notification 12). Email reset và Notification SMTP đã được xác minh với Mailpit; SMTP thật/Gmail chưa cấu hình. Production build frontend đã pass.
- Đã chốt và triển khai DEC-007: booking thứ hai cùng customer/category có status PENDING_ADMIN_REVIEW và giữ quota/slot; Admin approve để chuyển REQUESTED hoặc reject; booking thứ ba bị chặn. Complaint workflow/context riêng và timezone/boundaries vẫn mở.
- Chưa có baseline tải/capacity production hay số liệu các API backend booking; kết quả dev server không dùng để kết luận sức tải production.
- Payment lifecycle/saga, push/SMS, centralized logs, reschedule và status history vẫn ngoài phạm vi các nhóm G7–G9 này.
