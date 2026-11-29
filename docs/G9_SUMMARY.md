# G9 — Tổng kết đã làm và chưa làm

## Đã làm

- G7: thêm Vitest, test auth/UI/booking, Playwright booking E2E, k6 smoke/load scripts và tích hợp CI.
- G8: thêm Playwright screenshot capture spec và mục lục; đã tạo đủ 7 ảnh cho trang chủ, danh mục, đăng ký, đăng nhập, booking modal, màn hình ADMIN và hộp thoại duyệt.
- Commit G7 được tạo riêng; phần G8/G9 được giữ ở working tree để không trộn phạm vi.

## Chưa làm hoặc chưa xác minh

- Playwright booking E2E chạy đạt 1/1; screenshot capture chạy đạt 1/1. E2E dùng API mocks nên chưa xác minh tích hợp backend thật.
- k6 production smoke đạt 1/1 (p95 53 ms cho một request); booking-load đạt 400/400 checks, 0 lỗi HTTP, p95 82 ms với tối đa 5 VU trên Next.js dev server. Scripts chỉ đo response trang web, không tạo booking ghi dữ liệu.
- CI đã được cấu hình tự chạy k6 smoke trên production build frontend sau khi build trong pipeline push/PR.
- Chưa có baseline tải/capacity production hay số liệu các API backend booking; kết quả dev server không dùng để kết luận sức tải production.
- Payment lifecycle/saga, push/SMS, centralized logs, reschedule và status history vẫn ngoài phạm vi các nhóm G7–G9 này.
