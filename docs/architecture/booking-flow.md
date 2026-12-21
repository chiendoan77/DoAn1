# Booking flow

## Luồng đã triển khai

1. CUSTOMER gửi `packageId`, `scheduledAt`, `address`, `description` tới `POST /api/bookings`.
2. Booking đồng bộ lấy package APPROVED và snapshot giá/tên/thời lượng từ Catalog; xác minh provider/category qua Profile.
3. Booking đếm booking mở cùng customer/category. Booking đầu tiên vào `REQUESTED`; booking thứ hai vào `PENDING_ADMIN_REVIEW`, giữ quota/slot đến khi Admin quyết định; booking thứ ba bị chặn.
4. Admin xem booking pending cùng booking mở trước đó qua review-context endpoint; approve chuyển booking thành `REQUESTED`, reject thành `REJECTED`. Complaint workflow riêng chưa có.
5. Provider được gán xem lịch sử và xử lý booking theo transition/ownership checks: từ `REQUESTED` sang `ACCEPTED` hoặc `REJECTED`; từ `ACCEPTED` sang `COMPLETED`.
6. Khi hoàn tất, Booking ghi `BookingCompleted` trong outbox; Notification phát inbox cho customer/provider.
7. Review xác minh eligibility qua Booking; khi submit review, `ReviewSubmitted` cập nhật rating projection ở Profile.

Slot overlap/quota checks, cancellation và Admin repeat-booking review đã triển khai. Reschedule, complaint workflow và Payment saga chưa triển khai.

## Luồng mục tiêu chưa triển khai

Core overlap/repeat-booking policy và hold lần hai đã chốt. Slot timezone/boundaries, complaint workflow/context visibility, reschedule/cancellation details và refund còn mở. Payment lifecycle/saga đang được hoãn. Các mục tiêu chưa hoàn tất không mô tả API đang chạy.
