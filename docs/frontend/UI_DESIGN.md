# UI Design

## Nguyên tắc

Public, customer, provider và admin là các khu vực điều hướng theo vai trò, không tạo service boundary mới. UI chỉ hỗ trợ điều hướng/quyền hiển thị; backend service owner vẫn quyết định authorization. Nội dung giao diện hiện dùng tiếng Việt.

## Shared design system

- Tailwind tokens dùng chung cho màu thương hiệu/trạng thái, khoảng cách, bán kính, bóng và focus.
- Shared UI gồm `Button`, `Badge`, `Dialog`, `ConfirmDialog`, `Toast`, `Skeleton`, `EmptyState`, form controls và `SafeImage`.
- Icon dùng `lucide-react`; tránh icon ký tự Unicode.
- `SessionProvider` dùng chung trạng thái account; Header hỗ trợ điều hướng theo role và menu mobile.
- `SafeImage` hiển thị fallback khi ảnh thiếu hoặc tải lỗi. Provider card dùng ảnh tỷ lệ 16/10; dialog và trang provider chọn tỷ lệ phù hợp nội dung.
- Dialog xác nhận được dùng cho thao tác có thay đổi trạng thái như lưu/ngừng package, duyệt/từ chối hồ sơ hoặc package, booking và review.

## Authentication

- `/register` và `/login` dùng hai cột trên desktop. Bảng minh họa nằm bên trái, dùng màu `brand-50`. Biểu mẫu bên phải rộng tối đa 480 px, có nút hiện mật khẩu. Trang đăng ký cho phép chọn vai trò khách hàng hoặc nhà cung cấp.
- Phiên còn hiệu lực mở `/` theo vai trò. Admin đến `/admin/providers`, nhà cung cấp đến `/provider-dashboard/packages`, khách hàng ở trang chủ. Đường dẫn gốc `/admin` và `/provider-dashboard` cũng chuyển theo quyền sau xác minh. Next.js chuyển `/provider` sang `/provider-dashboard` trước khi kiểm tra phiên.
- Menu tài khoản nhà cung cấp có liên kết quản lý gói và hồ sơ. Theo [DEC-009](../DECISIONS.md#dec-009--provider-sửa-hồ-sơ-phải-được-duyệt-lại), sửa hồ sơ cần gửi duyệt lại.

## Public browse và đặt lịch

- Trang chủ hiển thị thẻ danh mục, đầu trang có liên kết dịch vụ. Tìm kiếm nhà cung cấp nằm ở trang danh mục. Email hỗ trợ dùng `support@nhatot.vn`.
- Thẻ nhà cung cấp được chọn dùng `aria-pressed=true` và viền `brand-600`. Khi chưa có gói được duyệt, biểu mẫu hiển thị thông báo và khóa nút Tiếp tục.
- Tên khách lấy từ phiên đăng nhập, địa chỉ điền từ hồ sơ nếu có. Người dùng cần chọn gói, giờ hẹn và nhập mô tả công việc.

- Trang dịch vụ cho phép mở dialog đặt lịch, không mở rộng card. Dialog hiển thị provider/package, ngày giờ, địa chỉ và mô tả công việc; khách chưa đăng nhập được hướng dẫn đăng nhập/đăng ký trước khi đặt.
- Dialog đặt lịch dùng `SafeImage`, tóm tắt provider/package, `datetime-local` theo locale Việt, helper cho trường thiếu và khóa cuộn nền. Có thể đóng bằng nút, Escape hoặc click nền.
- Luồng gửi booking hiện có phải giữ nguyên; chi tiết eligibility và trạng thái xem [API reference](../API_DOCUMENTATION.md) cùng service docs.

## Responsive, accessibility và trạng thái

- Header có menu mobile; thiết kế responsive hiện có nhưng breakpoint/UX threshold cụ thể chưa được xác nhận thành NFR.
- Dialog hỗ trợ thao tác đóng bằng Escape; shared controls có trạng thái focus. Mục tiêu WCAG và kiểm thử axe/Lighthouse chưa được xác nhận/chưa có bằng chứng hiện hành.
- Một số màn hình vẫn dùng CSS Modules; shared components và tokens là cơ chế dùng chung, không có yêu cầu phải chuyển toàn bộ CSS trong đợt này.
- Mock browser E2E và full-stack E2E với backend thật có script/project riêng. Kết quả chạy gần nhất được ghi trong [DEVELOPMENT_STATUS](../DEVELOPMENT_STATUS.md); không suy diễn thành kiểm thử accessibility.
