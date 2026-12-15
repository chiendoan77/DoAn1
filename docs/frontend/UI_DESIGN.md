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

- `/register` và `/login` dùng layout hai cột trên desktop, panel xanh sát mép phải; form căn giữa cột trái với chiều rộng tối đa 480px.
- Register xếp hai cột cho cặp Họ tên/Tên đăng nhập và Email/Số điện thoại; role card cao 68px, trạng thái chọn có viền xanh 2px và dấu tick.
- Input cao 48px; icon nằm trong wrapper căn giữa, padding trái thống nhất; mật khẩu có nút hiện/ẩn và autofill không đổi nền.
- Auth layout có header tối giản, tiêu đề panel, benefit cards và trust strip. Kích thước desktop tham chiếu: 1366×768, 1440×900 và 1920×1080.

## Public browse và đặt lịch

- Header giữ tìm kiếm và điều hướng category; landing page không lặp category/provider featured section hoặc đặt thêm ô tìm kiếm dưới hero. Email hỗ trợ mở bằng liên kết `support@nhatot.vn`.
- Trang dịch vụ cho phép mở dialog đặt lịch, không mở rộng card. Dialog hiển thị provider/package, ngày giờ, địa chỉ và mô tả công việc; khách chưa đăng nhập được hướng dẫn đăng nhập/đăng ký trước khi đặt.
- Dialog đặt lịch dùng `SafeImage`, tóm tắt provider/package, `datetime-local` theo locale Việt, helper cho trường thiếu và khóa cuộn nền. Có thể đóng bằng nút, Escape hoặc click nền.
- Luồng gửi booking hiện có phải giữ nguyên; chi tiết eligibility và trạng thái xem [API reference](../API_DOCUMENTATION.md) cùng service docs.

## Responsive, accessibility và trạng thái

- Header có menu mobile; thiết kế responsive hiện có nhưng breakpoint/UX threshold cụ thể chưa được xác nhận thành NFR.
- Dialog hỗ trợ thao tác đóng bằng Escape; shared controls có trạng thái focus. Mục tiêu WCAG và kiểm thử axe/Lighthouse chưa được xác nhận/chưa có bằng chứng hiện hành.
- Một số màn hình vẫn dùng CSS Modules; shared components và tokens là cơ chế dùng chung, không có yêu cầu phải chuyển toàn bộ CSS trong đợt này.
- Mock browser E2E và full-stack E2E với backend thật có script/project riêng. Kết quả chạy gần nhất được ghi trong [DEVELOPMENT_STATUS](../DEVELOPMENT_STATUS.md); không suy diễn thành kiểm thử accessibility.
