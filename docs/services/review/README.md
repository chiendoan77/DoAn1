# Review Service

## Vai trò và ranh giới

Review sở hữu nội dung review, quyền sửa/kiểm duyệt và submission workflow. Booking xác minh eligibility; Review không đọc Booking database. Chạy port 8088, schema `doan1_review`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `POST /api/reviews` | CUSTOMER/PROVIDER participant | Tạo review sau xác minh Booking. |
| `PUT /api/reviews/{reviewId}` | Tác giả | Chỉ sửa số sao và nhận xét của bài đang hiển thị. Bài bị ẩn trả 403. |
| `GET /api/reviews/mine` | Đã đăng nhập | Danh sách bài của tài khoản hiện tại. |
| `GET /api/reviews/target/{targetId}` | Công khai qua Gateway | Chỉ bài đang hiển thị. Không trả `reviewerAccountId` hoặc `bookingId`. |
| `GET /internal/reviews/provider-visibility` | Khóa của Profile | Trả `reviewId`, `targetId`, `rating`, `hidden` cho đích PROVIDER, kể cả bài ẩn. Mặc định 200, tối đa 500 dòng mỗi trang. |
| `GET /api/admin/reviews`, `PATCH /api/admin/reviews/{reviewId}/moderation` | ADMIN | Tra cứu và ẩn hoặc hiện lại. API yêu cầu `hidden`, cho phép bỏ `reason` (tối đa 500 ký tự). |

Contracts/OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Review sở hữu schema `doan1_review`, Flyway và Hibernate `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `reviews` | Booking/reviewer/target references, rating/comment, moderation metadata và timestamps; unique theo booking/reviewer. |
| `review_outbox_events` | Event payload/status dùng để phát review change. |
| `admin_audit_logs` | Audit Admin ẩn/hiện review (kèm lý do và adminId). |

Không có foreign key xuyên service. Profile sở hữu rating projection; Review không lưu projection này.

## Sự kiện

Review hỏi Booking trước khi mở giao dịch tạo đánh giá. Khi tạo hoặc sửa, Review ghi `ReviewSubmitted` cùng giao dịch với đánh giá. `occurredAt` là thời điểm tạo hoặc lần sửa tương ứng. Khi trạng thái ẩn thay đổi, Review ghi `ReviewVisibilityChanged`. Publisher gửi qua RabbitMQ rồi chờ xác nhận trước khi đánh dấu đã gửi. [Profile](../profile/README.md#sự-kiện) cập nhật điểm theo mã đánh giá và mốc sự kiện.

## Quy tắc nghiệp vụ riêng

- Chỉ participant của booking COMPLETED mới gửi review; mỗi account một review cho mỗi booking.
- Admin ghi nhật ký khi kiểm duyệt. Hộp thoại trên web yêu cầu nhập lý do, trong khi DTO `ModerateReviewRequest` cho phép bỏ trống.
- Trên [Lịch sử hoạt động](../../WEB_VERIFICATION_2026-12-29.html#retest-17), tác giả có thể sửa số sao và nhận xét của bài đang hiển thị. Bài ẩn không có nút sửa hoặc tạo lại. Chưa hỗ trợ xóa hay giải quyết tranh chấp. Endpoint import legacy đã được gỡ bỏ (2026-12-20).

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `REVIEW_BOOKING_API_KEY`, `PROFILE_REVIEW_API_KEY` và RabbitMQ. Xem `.env.example`; không expose API key ra browser.
