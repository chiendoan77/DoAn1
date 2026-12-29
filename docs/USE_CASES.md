# Use cases

Bảng mô tả hành vi hiện tại. Phạm vi còn mở nằm trong [câu hỏi cần xác nhận](./requirements/open-questions.md).

| ID | Use case | Actor chính | Kết quả |
|---|---|---|---|
| UC-01 | Đăng ký/đăng nhập | Khách hàng, nhà cung cấp | Tài khoản/phiên được xác thực. |
| UC-02 | Duyệt và xem dịch vụ | Khách hàng | Thông tin dịch vụ/nhà cung cấp được hiển thị. |
| UC-03 | Đăng ký cung cấp dịch vụ | Nhà cung cấp | Nộp hồ sơ ở trạng thái `PENDING`. Sửa nội dung hồ sơ cần duyệt lại theo DEC-009. |
| UC-04 | Duyệt hồ sơ nhà cung cấp | Admin | Hồ sơ được cập nhật trong Profile service. |
| UC-05 | Tạo booking | Khách hàng | Booking được ghi nhận; category quota/slot overlap được kiểm tra. |
| UC-06 | Xử lý booking | Nhà cung cấp | Booking được chấp nhận/từ chối/cập nhật theo state machine. |
| UC-07 | Xử lý booking lặp | Khách hàng, Admin | Lịch mở thứ hai cùng danh mục giữ chỗ chờ Admin xử lý. Lịch thứ ba bị chặn. |
| UC-08 | Hủy lịch | Khách đặt, nhà cung cấp được gán, Admin | Có thể hủy cả ba trạng thái mở. Đổi lịch chưa triển khai. |
| UC-09 | Thanh toán | Khách hàng | Chưa triển khai: `payment-service` đã bị loại bỏ (DEC-019). |
| UC-10 | Đánh giá hai chiều | Khách hàng, nhà cung cấp | Mỗi bên review một lần sau khi hoàn tất booking. |
| UC-11 | Quản lý nền tảng | Admin | Các thao tác được thực hiện bởi domain sở hữu, không qua service CRUD tổng hợp. |

Các luồng lỗi, ngoại lệ và acceptance criteria cần được cụ thể hóa sau khi trả lời các câu hỏi mở.

## Danh mục dịch vụ động (đã xác nhận)

| ID | Use case | Actor chính | Kết quả |
|---|---|---|---|
| UC-12 | Quản lý danh mục dịch vụ | Admin | Tạo/sửa/bật/tắt category trong Catalog; category mới dùng được mà không sửa source hoặc migration. |
| UC-13 | Đăng ký thêm danh mục cung cấp | Nhà cung cấp, Admin | Provider đăng ký không giới hạn category; từng yêu cầu chờ Admin, được duyệt/từ chối hoặc rút khi còn pending. Category đã duyệt tiếp tục hoạt động trong lúc yêu cầu mới chờ. |
