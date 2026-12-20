# Quy tắc nghiệp vụ

## Đã xác nhận

| ID | Quy tắc |
|---|---|
| BR-001 | Backend kiểm tra role và quyền tài nguyên; UI gating không thay thế authorization. |
| BR-002 | Provider chỉ không khả dụng trong slot bị overlap với booking đã nhận. Khung giờ được tính theo khoảng nửa mở [scheduledAt, endAt) với endAt = scheduledAt + packageDurationMinutes. Trùng slot tính với các booking ở trạng thái `REQUESTED`, `PENDING_ADMIN_REVIEW` hoặc `ACCEPTED`. Trả về HTTP 409 khi xung đột. |
| BR-003 | Mỗi khách tối đa hai booking đang mở trong cùng category. Trạng thái `REQUESTED`, `PENDING_ADMIN_REVIEW` và `ACCEPTED` được tính là đang mở; khi booking chuyển sang `CANCELLED`, `REJECTED` hoặc `COMPLETED`, quota được giải phóng ngay lập tức. Lần đặt thứ ba bị chặn (HTTP 409). Đây là quota booking của khách, không giới hạn số category một provider được đăng ký. |
| BR-004 | Hủy lịch hẹn: Khách hàng, Nhà cung cấp của booking và Admin đều có quyền hủy khi booking chưa hoàn thành (`REQUESTED`, `PENDING_ADMIN_REVIEW` hoặc `ACCEPTED`), lý do hủy là tùy chọn. Khi hủy, trạng thái chuyển sang `CANCELLED`, outbox phát sự kiện `BookingCancelled` (kèm vai trò người hủy) để Notification gửi thông báo. |
| BR-005 | Customer và provider có thể đánh giá nhau sau khi booking hoàn tất; mỗi bên tối đa một review trên mỗi booking. |
| BR-006 | (Đã loại bỏ theo DEC-019) `payment-service` không còn trong hệ thống; khi triển khai thanh toán sẽ thiết kế lại theo provider cụ thể. |
| BR-007 | Admin Portal dùng JWT + role ADMIN; API key chỉ dành cho server-to-server integration, không nhúng vào browser. |
| BR-008 | Admin actions thực thi qua service sở hữu nghiệp vụ/dữ liệu; không có `admin-service` mặc định hoặc DB access xuyên service. |
| BR-009 | Catalog là nguồn sự thật duy nhất của danh mục dịch vụ. Public API chỉ trả category đang active theo `displayOrder`; tắt category ẩn nó và chặn gói/booking mới nhưng không đổi package/booking cũ hoặc snapshot. |
| BR-010 | Provider có thể đăng ký không giới hạn category. Mỗi category cần được Admin duyệt riêng; chỉ category `APPROVED` của profile `APPROVED`, không suspended và đang active mới dùng cho public lookup/package eligibility. Thêm category không làm profile hoặc category đã duyệt về `PENDING`; category bị từ chối có thể gửi lại và yêu cầu đang chờ có thể rút. |

## Cần xác nhận trước khi implement logic tương ứng

- Booking lần hai chờ Admin duyệt hay vẫn tiếp tục quy trình; complaint fields/PII nào Admin được xem.
- Review sửa/xóa/moderation.
- Giá, refund, provider assignment, payment provider và settlement.

Không hardcode các chính sách còn mở.
