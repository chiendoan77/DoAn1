# Ảnh giao diện

Ảnh được tạo bằng `npm run test:screenshots` từ thư mục `front-end` (Playwright mở frontend tại `localhost:3000`, desktop viewport 1600 × 1300; ảnh full-page có thể cao hơn). Dữ liệu lịch hẹn và hồ sơ ADMIN trong ảnh là dữ liệu mock của capture test.

17 ảnh PNG được giữ nguyên nội dung pixel và metadata; hai ảnh Admin Backup mới kiểm tra bố cục ở 375px và 768px.

| Ảnh | Trang | Ghi chú |
|---|---|---|
| 1 | [Trang chủ](./home.png) | `/` | Trang khám phá dịch vụ |
| 2 | [Danh mục dịch vụ](./service-category.png) | `/services/cleaning` | Danh sách nhà cung cấp |
| 3 | [Cửa sổ đặt lịch](./booking-dialog.png) | `/services/cleaning` | Gói, ngày giờ, địa chỉ và mô tả đã điền |
| 4 | [Đăng ký](./register.png) | `/register` | Form tạo tài khoản |
| 5 | [Đăng nhập](./login.png) | `/login` | Form đăng nhập |
| 6 | [ADMIN duyệt hồ sơ](./admin-provider-approval.png) | `/admin/providers` | Danh sách hồ sơ chờ duyệt |
| 7 | [Xác nhận duyệt](./admin-provider-approval-confirm.png) | `/admin/providers` | Hộp thoại xác nhận duyệt hồ sơ |
| 8 | [ADMIN duyệt yêu cầu danh mục](./admin-provider-category-requests.png) | `/admin/providers` | Duyệt danh mục độc lập với trạng thái hồ sơ |
| 9 | [ADMIN quản lý danh mục](./admin-categories.png) | `/admin/categories` | Tạo và quản lý danh mục dịch vụ |
| 10 | [ADMIN kiểm duyệt đánh giá](./admin-reviews.png) | `/admin/reviews` | Danh sách đánh giá cần kiểm duyệt |
| 11 | [ADMIN quản lý tài khoản](./admin-accounts.png) | `/admin/accounts` | Tài khoản và trạng thái |
| 12 | [ADMIN tra cứu lịch hẹn](./admin-bookings.png) | `/admin/bookings` | Danh sách lịch hẹn |
| 13 | [Lịch sử hoạt động](./history.png) | `/history` | Lịch hẹn và hồ sơ khách hàng |
| 14 | [Hồ sơ nhà cung cấp](./provider-profile.png) | `/provider-dashboard/profile` | Hồ sơ và trạng thái phê duyệt |
| 15 | [Quên mật khẩu](./forgot-password.png) | `/forgot-password` | Form yêu cầu gửi hướng dẫn đặt lại mật khẩu |
| 16 | [Admin Backup 375px](./admin-backups-375.png) | `/admin/backups` | Bố cục mobile và terminal xuống dưới |
| 17 | [Admin Backup 768px](./admin-backups-768.png) | `/admin/backups` | Bố cục tablet và terminal xuống dưới |

## Xem nhanh

### Trang chủ và danh mục dịch vụ

![Ảnh chụp trang chủ](./home.png)

![Ảnh chụp danh mục dịch vụ](./service-category.png)

### Đăng ký và đăng nhập

![Ảnh chụp trang đăng ký](./register.png)

![Ảnh chụp trang đăng nhập](./login.png)

### Đặt lịch và duyệt hồ sơ

![Cửa sổ đặt lịch có thông tin đã điền](./booking-dialog.png)

![Màn hình ADMIN duyệt hồ sơ nhà cung cấp](./admin-provider-approval.png)

![Hộp thoại xác nhận duyệt hồ sơ](./admin-provider-approval-confirm.png)

### Quản trị và tài khoản

![Màn hình ADMIN duyệt yêu cầu danh mục](./admin-provider-category-requests.png)

![Màn hình ADMIN quản lý danh mục dịch vụ](./admin-categories.png)

![Màn hình ADMIN kiểm duyệt đánh giá](./admin-reviews.png)

![Màn hình ADMIN quản lý tài khoản](./admin-accounts.png)

![Màn hình ADMIN tra cứu lịch hẹn](./admin-bookings.png)

![Lịch sử hoạt động khách hàng](./history.png)

![Hồ sơ nhà cung cấp](./provider-profile.png)

![Form quên mật khẩu](./forgot-password.png)

### Admin Backup responsive

![Admin Backup 375px](./admin-backups-375.png)

![Admin Backup 768px](./admin-backups-768.png)
