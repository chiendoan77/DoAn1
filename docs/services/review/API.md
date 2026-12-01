# Review API

Public API đi qua Gateway; JWT/role được kiểm tra trong Review. Internal APIs không được route qua Gateway.

| Method | Path | Quyền | Hợp đồng |
|---|---|---|---|
| POST | `/api/reviews` | CUSTOMER/PROVIDER | Body `{bookingId, rating, comment?}`; Booking phải xác nhận eligibility. |
| PUT | `/api/reviews/{reviewId}` | Người đánh giá sở hữu | Sửa số sao và bình luận của chính mình (`{rating, comment}`); phát lại sự kiện `ReviewSubmitted` để cập nhật điểm trung bình. |
| PATCH | `/api/admin/reviews/{reviewId}/moderation` | ADMIN | Kiểm duyệt ẩn/hiện đánh giá (`{hidden, reason}`). |
| GET | `/api/reviews/target/{targetId}` | Public | Lấy danh sách đánh giá công khai (chưa bị ẩn) của nhà cung cấp hoặc khách hàng, có phân trang `page`, `size`. |
| GET | `/api/admin/reviews?page=0&size=20` | ADMIN | Danh sách toàn bộ đánh giá trong hệ thống (gồm cả đánh giá bị ẩn) để kiểm duyệt; `size` tối đa 100. |
| GET | `/api/reviews/mine` | Authenticated | Danh sách review của account hiện tại. |
| POST | `/internal/migration/reviews/import` | Review migration API key | Import danh sách review legacy; bỏ qua ID đã tồn tại và không phát event. |

Review gọi `GET /internal/bookings/{bookingId}/review-eligibility` ở Booking bằng service-specific API key. `ReviewSubmitted` chứa event/review IDs, target ID/role, rating và thời điểm; Profile là consumer cập nhật rating.
