# Vai trò người dùng

Identity hiện gán một vai trò cho mỗi tài khoản. Khách chưa đăng nhập có thể duyệt danh mục, gói và nhà cung cấp công khai, đọc đánh giá đang hiển thị theo đối tượng.

| Vai trò | Mục tiêu | Quyền hiện tại |
|---|---|---|
| Khách hàng | Tìm và đặt dịch vụ. | Quản lý hồ sơ, đặt và hủy lịch của mình, đánh giá nhà cung cấp sau khi hoàn tất. |
| Nhà cung cấp | Cung cấp dịch vụ và xử lý công việc. | Quản lý hồ sơ/dịch vụ của mình; nhận/từ chối/cập nhật booking; đánh giá khách hàng sau hoàn tất. |
| Quản trị viên | Vận hành và kiểm duyệt. | Quản lý tài khoản, hồ sơ, danh mục, gói, lịch hẹn, đánh giá và sao lưu. Khi xét lịch lặp, xem lịch chờ và lịch mở trước đó nếu có. |

## Nguyên tắc phân quyền

- Role không phải service boundary.
- API được bảo vệ kiểm tra xác thực và quyền theo vai trò hoặc quan hệ với tài nguyên. Thanh toán và hồ sơ khiếu nại riêng chưa được triển khai.
- Ẩn nút trên frontend không thay thế authorization phía backend.
- Tách vai trò `ADMIN` thành service riêng không được suy ra từ việc có Admin Portal.
- Chi tiết role đơn/đa vai trò, phân cấp admin và audit còn cần xác nhận.
- Admin Portal xác thực bằng JWT + role `ADMIN`; API key chỉ dành cho server-to-server integration.
