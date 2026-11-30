# Requirements — Booking

> CRUD cơ bản, participant history, state transitions, package lookup/snapshots và BookingCompleted outbox đã triển khai. Core policy đã xác nhận: chặn slot overlap, tối đa hai booking mở/category/customer; booking thứ hai chờ Admin duyệt, lần ba bị chặn. Source đã được cập nhật để giữ status PENDING_ADMIN_REVIEW trong quota/slot cho tới khi duyệt/từ chối hoặc khách hủy. Slot timezone/boundaries và complaint workflow còn mở.

## 1. Giới thiệu

Booking quản lý yêu cầu sử dụng dịch vụ, slot, vòng đời công việc và các thao tác Admin liên quan.

## 2. Mục tiêu và phạm vi

Cho khách tạo/tra cứu booking; provider xử lý booking được gán; Admin tra cứu/review theo quyền. Tạo/lịch sử cơ bản, provider state transitions và Admin review queue đã triển khai. Source kiểm tra slot overlap và tối đa hai booking mở cùng category; booking thứ hai chờ Admin duyệt, booking thứ ba bị chặn. Slot timezone/boundaries và complaint context còn mở (OQ-005/010/017).

## 3. Trách nhiệm nghiệp vụ

- Sở hữu booking; schedule allocation và status history chưa triển khai.
- Kiểm tra state transition và provider/customer ownership; source hiện chặn slot overlap theo interval `[scheduledAt, endAt)`.
- Source chuyển booking thứ hai thành `PENDING_ADMIN_REVIEW`; trạng thái này giữ quota và slot, chỉ Admin quyết định `REQUESTED` (approve) hoặc `REJECTED` (reject). Booking thứ ba bị chặn.
- Booking là source of truth cho trạng thái/participants và xác minh Review eligibility; Review service lưu review.

## 4. Chức năng thuộc phạm vi

Đã triển khai tạo booking từ package, customer/provider history, provider accept/reject/complete, package snapshots và BookingCompleted outbox. Source checks cho overlap/quota, cancellation và Admin query/review đã có. Booking thứ hai chờ Admin; complaint workflow riêng chưa có. Đổi lịch chưa có; Review service sở hữu review records sau eligibility check từ Booking.

## 5. Chức năng ngoài phạm vi

Credential, provider profile/catalog/price source of truth, Payment ledger và DB access sang service khác.

## 6. Actors

Khách hàng, provider được phân công, Admin; Profile/Identity/Marketplace qua API/DTO.

## 7. Functional Requirements

- `BOOK-FR-001` (Đã xác nhận): khách hàng tạo booking từ package đã duyệt, ngày/giờ, địa chỉ và mô tả; giá/tên/thời lượng được snapshot.
- `BOOK-FR-002` (Đã xác nhận): provider xử lý booking được phân công qua state transition hợp lệ.
- `BOOK-FR-003` (Đã xác nhận): khách/provider xem booking thuộc phạm vi quyền; Admin tra cứu/xử lý.
- `BOOK-FR-004` (Đã xác nhận phần overlap): source chặn overlap theo `[scheduledAt, endAt)`; assignment, timezone và boundary policy còn mở.
- `BOOK-FR-005` (Đã xác nhận): tối đa hai booking mở/category/customer; booking thứ hai `PENDING_ADMIN_REVIEW`, lần thứ ba bị chặn. Open statuses đã thống nhất gồm `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED`; `REJECTED`, `CANCELLED`, `COMPLETED` giải phóng quota. Complaint context còn mở.
- `BOOK-FR-006` (Đã xác nhận): customer/provider có thể review nhau sau booking completed, tối đa một review mỗi bên/booking; Booking xác minh eligibility, Review lưu review.
- `BOOK-FR-007` (Đề xuất): đổi/hủy booking theo policy được xác nhận.

## 8. Non-functional Requirements

Không nhận status tùy ý từ client; validate request; tránh lộ booking/complaint ngoài quyền; quota checks được serialize theo customer/category và slot checks theo provider bằng row lock trong Booking DB. Chưa đặt tải/latency target.

## 9. Business Rules

- Booking xác minh package APPROVED qua Catalog và provider/category qua Profile API/DTO; lưu snapshots mà không truy cập DB service khác.
- Source coi provider bận ở các interval `[scheduledAt, endAt)` bị overlap; timezone/boundaries và assignment method cần chốt.
- Source tính `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED` là booking mở theo category ID/customer; status terminal giải phóng quota.
- Booking thứ hai chờ Admin review; cảnh báo hiện ở giao diện sau khi gửi. Complaint workflow/context riêng chưa có, cần chốt nội dung và visibility.
- Không sử dụng transaction database xuyên service.

## 10. Use Cases

- `BOOK-UC-01`: khách tạo booking.
- `BOOK-UC-02`: provider nhận/từ chối/cập nhật/hoàn thành booking.
- `BOOK-UC-03`: customer/provider/Admin xem booking theo quyền.
- `BOOK-UC-04`: phát hiện slot overlap.
- `BOOK-UC-05`: booking mở thứ hai cùng category/customer chuyển sang chờ Admin; Admin xem booking mở trước đó rồi approve/reject.
- `BOOK-UC-06`: Booking xác minh điều kiện; hai bên gửi review qua Review service sau completed.

## 11. Input / Output

API hiện tại nhận packageId, scheduledAt, address và description. Response gồm booking ID, package ID/name/price/duration snapshots, category/provider/customer snapshots, thời gian/địa chỉ/mô tả và status. Booking lặp thứ hai được trả về với status `PENDING_ADMIN_REVIEW`; UI thông báo khách đang chờ Admin.

## 12. API endpoints dự kiến

- `POST /api/bookings`
- `GET /api/bookings/mine`
- `PATCH /api/provider/bookings/{bookingId}/status`
- `GET /api/admin/bookings/{bookingId}/review-context` và `PATCH /api/admin/bookings/{bookingId}/review` (JWT/ADMIN).
- `GET /internal/bookings/{bookingId}/review-eligibility` (API key; Review gọi)
- Admin query/review actions theo quyền.

## 13. Request / Response

Request dùng `packageId`, `scheduledAt`, `address`, `description`; status là `REQUESTED` hoặc `PENDING_ADMIN_REVIEW` tùy quota. Booking thứ hai dùng Admin hold và có API review. Complaint context riêng chưa có contract/implementation.

## 14. Xác thực và phân quyền

Tạo booking yêu cầu CUSTOMER; provider actions yêu cầu provider được gán; Admin APIs yêu cầu JWT/ADMIN. Server-to-server API key nếu cần chỉ cho internal integrations, scoped và không expose cho browser. Review context chỉ dành cho Admin; response gồm booking pending và booking mở trước đó. Complaint workflow riêng chưa có.

## 15. Dữ liệu service sở hữu

Booking ID, customer/provider/category/package references, package/participant snapshots, scheduledAt, address/request snapshot, current status và outbox events.

## 16. Database schema dự kiến

Entity hiện tại: `Booking` trong bảng `bookings`; migration V6 mở rộng status để lưu `PENDING_ADMIN_REVIEW`, V7 thêm `booking_creation_locks` cho serialization quota/slot. `BookingStatusHistory`/`ScheduleAllocation` chưa có.

## 17. Quan hệ với service khác

Identity cung cấp claims; Catalog xác thực package và Profile xác thực provider/category. Payment integration chưa có implementation. Không có FK/join trực tiếp sang DB khác.

## 18. Cách giao tiếp

REST/DTO đồng bộ với Catalog để xác minh package, Profile để xác minh provider; Review gọi internal eligibility endpoint. `BookingCompleted` được ghi bằng outbox; không transaction xuyên service. Gateway là public entry, internal endpoints không qua Gateway. Payment integration chưa có.

## 19. Events phát ra/nhận vào

Booking phát `BookingCompleted` qua RabbitMQ outbox để Notification. Payment events/saga chưa làm.

## 20. Lỗi và ngoại lệ

Validation error, unauthenticated, forbidden, not found, invalid transition, slot conflict, repeat quota reached, pending Admin review, dependency unavailable. Không để lộ complaint/tài nguyên ngoài quyền.

## 21. Acceptance Criteria

- Booking hợp lệ tạo đúng status và quyền sở hữu.
- Overlap slot bị xử lý conflict; slot không trùng không bị khóa toàn provider.
- Booking category/customer lần hai chờ Admin review; provider không thể nhận trước approve; lần ba bị chặn.
- Chuyển status trái phép không thay đổi state.
- Review eligibility chỉ trả true sau completion cho đúng customer/provider participant; Review giới hạn một review mỗi reviewer/booking.

## 22. Test Cases

- Unit: state machine, interval overlap, category quota/review decision.
- Integration: simultaneous requests không vượt quota/slot, ownership, Admin context and review transitions.
- API: create/read/accept/reject/complete/forbidden.
- Review: incomplete booking denied, each side once, duplicate rejected.

## 23. Vấn đề chưa xác nhận

Provider selection/assignment; slot duration/timezone/boundary; complaint visibility/content; cancellation/reschedule details; Review edit/delete/moderation; pricing/payment timing.

## 24. Chức năng chưa triển khai

Đã triển khai: tạo booking sau khi Catalog xác minh package và Profile xác minh provider; lưu package snapshots; lịch sử customer/provider; provider status transitions có kiểm tra ownership; endpoint eligibility yêu cầu API key, COMPLETED và participant; `BookingCompleted` transactional outbox; Flyway migrations/tests; slot/quota checks; status `PENDING_ADMIN_REVIEW`, API Admin approve/reject, cancel và Admin booking query. Chưa triển khai: complaint workflow/context riêng, reschedule policy và status history.
