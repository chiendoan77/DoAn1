# Review Service

## Vai trò và ranh giới

Review sở hữu nội dung review, quyền sửa/kiểm duyệt và submission workflow. Booking xác minh eligibility; Review không đọc Booking database. Chạy port 8088, schema `doan1_review`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `POST /api/reviews` | CUSTOMER/PROVIDER participant | Tạo review sau xác minh Booking. |
| `PUT /api/reviews/{reviewId}` | Reviewer owner | Sửa rating/comment của review mình. |
| `GET /api/reviews/mine`, `/api/reviews/target/{targetId}` | Authenticated | Review của account hoặc review theo target (Gateway yêu cầu Bearer JWT cho mọi `/api/reviews/**`). |
| `GET /api/admin/reviews`, `PATCH /api/admin/reviews/{reviewId}/moderation` | ADMIN | Tra cứu và ẩn/hiện review với reason. |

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

Review gọi Booking eligibility API trước khi mở giao dịch ghi. Trường `occurredAt` của `ReviewSubmitted` là thời điểm tạo khi gửi lần đầu và thời điểm sửa khi cập nhật. Review và `ReviewSubmittedEvent` outbox row được commit atomically; publisher gửi qua RabbitMQ sau broker confirmation. Profile tiêu thụ event idempotently theo review ID để cập nhật rating projection.

## Quy tắc nghiệp vụ riêng

- Chỉ participant của booking COMPLETED mới gửi review; mỗi account một review cho mỗi booking.
- Người đánh giá chỉ sửa review thuộc quyền của mình; Admin moderation yêu cầu reason.
- Moderation/edit có route trong code; dispute workflow chưa có. Endpoint import legacy đã được gỡ bỏ (2026-12-20).

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, `REVIEW_BOOKING_API_KEY` và RabbitMQ. Xem `.env.example`; không expose API key ra browser.
