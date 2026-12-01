# Profile API

Public API qua Gateway; JWT role/ownership được kiểm tra trong Profile. Endpoint `/internal/**` không qua Gateway.

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/services/{categoryId}/providers?limit=10` | Public | Danh sách provider đã duyệt ở trang đầu (tương thích cũ); mặc định 10, limit tối đa 12. |
| GET | `/api/services/{categoryId}/providers/page?page=0&limit=10` | Public | Trang provider đã duyệt, gồm `content`, `totalElements`, `totalPages`, `size`, `number`; mặc định 10, limit tối đa 12. |
| GET | `/api/services/providers/search?categoryId=...&q=...&minRating=...&sort=rating&page=0&limit=10` | Public | Tìm kiếm theo từ khóa (tên, mô tả, địa chỉ), điểm đánh giá tối thiểu và danh mục; `sort` hỗ trợ `rating`, `reviews`, `name`; tối đa 12 kết quả/trang. |
| GET | `/api/services/providers/{providerId}` | Public | Chi tiết provider đã duyệt, không bị suspension. |
| GET | `/api/services/{categoryId}/providers/{providerId}` | Public | Provider đã duyệt thuộc category. |
| POST | `/api/provider/applications` | PROVIDER | Tạo provider application với `fullName`, `phoneNumber`, `categoryIds`, `address`, `imageUrl`, `description`; phản hồi hồ sơ riêng của chủ sở hữu. |
| GET | `/api/provider/profile` | PROVIDER | Xem hồ sơ của mình, gồm số điện thoại liên hệ. Trường `phoneNumber` chỉ có trong các endpoint hồ sơ riêng tư này. |
| PUT | `/api/provider/profile` | PROVIDER | Cập nhật `fullName`, `phoneNumber` và các trường hồ sơ; trạng thái về `PENDING`. |
| GET | `/api/customer/profile` | CUSTOMER | Xem hồ sơ khách hàng. |
| PUT | `/api/customer/profile` | CUSTOMER | Tạo/cập nhật `{displayName, phoneNumber, defaultAddress, avatarUrl}`; avatar là URL HTTPS tùy chọn. |
| GET | `/api/admin/providers/pending` | ADMIN | Hồ sơ chờ duyệt. |
| GET | `/api/admin/providers?page=0&size=20` | ADMIN | Danh sách mọi hồ sơ nhà cung cấp, gồm trạng thái duyệt và `suspended`; tối đa 100 hồ sơ/trang. |
| POST | `/api/admin/providers` | ADMIN | ADMIN tạo hộ hồ sơ nhà cung cấp ở trạng thái APPROVED ngay lập tức (`identityAccountId`, `fullName`, `categoryIds`, `address`, `imageUrl`, `description`). |
| PATCH | `/api/admin/providers/{providerId}/approval` | ADMIN | Approve/reject hồ sơ đang `PENDING`, hỗ trợ lưu lý do từ chối `reason`. |
| PATCH | `/api/admin/providers/{providerId}/suspension` | ADMIN | Suspend/unsuspend provider profile (`{suspended}`). |
| GET | `/internal/providers/{providerId}?categoryId=...` | Booking API key | Provider đủ điều kiện cho booking. |
| GET | `/internal/profiles/providers/{accountId}/eligibility` | Catalog API key | Kiểm tra provider account/profile đã active và approved. |
| POST | `/internal/profiles/providers/{providerId}/rating-reviews` | Review service API key | Nhận rating projection được tiêu thụ từ event `ReviewSubmitted`; duplicate ID là idempotent. |

Profile gọi Identity qua API key riêng để kiểm tra account đang ACTIVE. Migration endpoint chỉ phục vụ import hồ sơ legacy và yêu cầu migration key.

Response public không để lộ `identityAccountId` hoặc `phoneNumber`; ID account chỉ xuất hiện trong DTO nội bộ cần thiết. Hồ sơ provider cũ có thể chưa có `phoneNumber`. Giao diện gói dịch vụ dùng số từ hồ sơ nếu có, nếu không thì fallback sang số đã đăng ký của tài khoản đăng nhập; giá trị fallback không được ghi vào hồ sơ và không tự chuyển trạng thái duyệt.
