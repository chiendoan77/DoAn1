# Quy tắc nghiệp vụ

## Đã xác nhận

| ID | Quy tắc |
|---|---|
| BR-001 | Backend kiểm tra role và quyền tài nguyên; UI gating không thay thế authorization. |
| BR-002 | Booking từ chối lịch trùng giờ của cùng nhà cung cấp với HTTP 409. Các trạng thái giữ chỗ gồm `REQUESTED`, `PENDING_ADMIN_REVIEW` và `ACCEPTED`. Truy vấn hiện dùng `[scheduledAt, endAt)` với thời lượng của gói. Chính sách biên và múi giờ còn mở theo [OQ-005](./requirements/open-questions.md). |
| BR-003 | Mỗi khách có tối đa hai lịch mở trong cùng danh mục. Lịch đầu là `REQUESTED`. Lịch thứ hai là `PENDING_ADMIN_REVIEW`, vẫn giữ chỗ và hạn mức. Admin duyệt chuyển thành `REQUESTED`, từ chối chuyển thành `REJECTED`. Lần thứ ba bị chặn với HTTP 409. `CANCELLED`, `REJECTED` và `COMPLETED` giải phóng hạn mức. |
| BR-004 | Hủy lịch hẹn: Khách hàng, Nhà cung cấp của booking và Admin đều có quyền hủy khi booking chưa hoàn thành (`REQUESTED`, `PENDING_ADMIN_REVIEW` hoặc `ACCEPTED`), lý do hủy là tùy chọn. Khi hủy, trạng thái chuyển sang `CANCELLED`, outbox phát sự kiện `BookingCancelled` (kèm vai trò người hủy) để Notification gửi thông báo. |
| BR-005 | Customer và provider có thể đánh giá nhau sau khi booking hoàn tất; mỗi bên tối đa một review trên mỗi booking. Tác giả có thể sửa khi bài đang hiển thị. Admin có thể ẩn hoặc hiện lại. |
| BR-006 | (Đã loại bỏ theo DEC-019) `payment-service` không còn trong hệ thống; khi triển khai thanh toán sẽ thiết kế lại theo provider cụ thể. |
| BR-007 | Admin Portal dùng JWT + role ADMIN; API key chỉ dành cho server-to-server integration, không nhúng vào browser. |
| BR-008 | Admin actions thực thi qua service sở hữu nghiệp vụ/dữ liệu; không có `admin-service` mặc định hoặc DB access xuyên service. |
| BR-009 | Catalog là nguồn sự thật duy nhất của danh mục dịch vụ. Public API chỉ trả category đang active theo `displayOrder`; tắt category ẩn nó và chặn gói/booking mới nhưng không đổi package/booking cũ hoặc snapshot. |
| BR-010 | Khi duyệt hồ sơ, Admin duyệt luôn các danh mục đang chờ của hồ sơ. Nhà cung cấp được đăng ký thêm không giới hạn, mỗi yêu cầu bổ sung được xét riêng. Yêu cầu mới không ảnh hưởng danh mục đã duyệt. Có thể rút yêu cầu đang chờ hoặc gửi lại nếu bị từ chối. Để dùng cho đặt lịch, cả hồ sơ và danh mục phải được duyệt, hồ sơ không bị đình chỉ và danh mục đang hoạt động. |

## Cần xác nhận trước khi implement logic tương ứng

- Quy tắc về múi giờ, biên khung giờ và dữ liệu khiếu nại Admin được xem.
- Xóa đánh giá, tiêu chí kiểm duyệt và giải quyết tranh chấp.
- Báo giá, thuế phí, phân công tự động, thanh toán, hoàn tiền và quyết toán.

Không hardcode các chính sách còn mở.
