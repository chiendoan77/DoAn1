# Giao tiếp giữa các thành phần

- Browser gọi API qua frontend và public API Gateway.
- Services giao tiếp bằng REST/DTO qua internal network; không gọi repository hoặc DB của nhau.
- Tác vụ cần dữ liệu domain khác phải gọi API sở hữu dữ liệu đó hoặc dùng snapshot đã thống nhất; không có transaction xuyên service.
- Booking đồng bộ hỏi Catalog package details và Profile provider eligibility trước khi lưu booking snapshot.
- Catalog, Profile, Booking và Review ghi sự kiện vào outbox cùng giao dịch với dữ liệu nghiệp vụ. Publisher chờ RabbitMQ xác nhận rồi đánh dấu đã gửi.
- Notification nhận sự kiện vòng đời gói, quyết định hồ sơ và danh mục, `BookingCompleted` và `BookingCancelled`. Khi hoàn tất, mã thông báo được tạo theo sự kiện và từng người nhận để chống trùng.
- Profile nhận `ReviewSubmitted` và `ReviewVisibilityChanged`. Khi đối soát, Profile đọc `GET /internal/reviews/provider-visibility` của Review rồi phát lại thông tin các hồ sơ đang bị đình chỉ. Catalog nhận sự kiện đình chỉ và mở khóa qua `profile.provider.suspension`.
- Payment service, `PaymentSucceeded`, payment outbox/saga không có trong backend hiện tại; xem [Kế hoạch Payment](../ROADMAP.md).
- Booking kiểm tra slot overlap và quota trong DB sở hữu. Booking thứ hai được giữ ở `PENDING_ADMIN_REVIEW`; Admin đọc review context qua endpoint riêng rồi approve/reject. Complaint workflow chưa có.
