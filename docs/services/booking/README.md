# Booking

Booking sở hữu yêu cầu đặt lịch, snapshot thông tin hai bên và trạng thái công việc.

Đã triển khai tạo booking cho CUSTOMER theo package đã duyệt, lịch sử riêng của customer/provider, kiểm tra quyền provider được gán khi cập nhật, và chuyển trạng thái `REQUESTED → ACCEPTED/REJECTED → COMPLETED`; booking lặp thứ hai chờ Admin ở `PENDING_ADMIN_REVIEW`. Booking lấy gói/giá từ Catalog, kiểm tra provider qua Profile và lưu snapshot tên, giá, thời lượng; không truy cập database service khác. Khi hoàn tất, outbox phát `BookingCompleted`.

Booking cung cấp endpoint nội bộ để Review kiểm tra booking hoàn tất và người tham gia trước khi nhận review; endpoint yêu cầu `X-Service-Api-Key`.

Source kiểm tra slot overlap và giới hạn hai booking đang mở/category/customer; đây là quota của khách, không phải giới hạn category của provider. Quota sử dụng category ID từ package snapshot (slug tối đa 40 ký tự), nên category mới không cần code/migration Booking. Row locks serialize việc tạo theo customer/category và provider để request đồng thời không vượt quota/slot. Booking mở thứ hai được đặt trạng thái `PENDING_ADMIN_REVIEW`; chỉ Admin có thể duyệt để chuyển thành `REQUESTED` hoặc từ chối thành `REJECTED`. Booking pending giữ quota và slot; khách hàng vẫn có thể hủy. Admin query/read/review và cancellation đã có; reschedule, complaint workflow, payment và status history chưa có. Boundary/timezone của slot vẫn cần xác nhận. Schema dùng Flyway với baseline và Hibernate `ddl-auto: validate`; cần dry-run nâng cấp trên bản sao dữ liệu hiện hữu trước rollout.

## Java package layout

`src/main/java/com/doan1/booking` separates `controller`, request/response DTOs, `entity`, `enums`, `mapper`, `service`, `repository`, internal clients and security. Tests are isolated in `src/test/java/com/doan1/booking`.
