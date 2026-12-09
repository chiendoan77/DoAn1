# Profile API

Public API qua Gateway; JWT role/ownership được kiểm tra trong Profile. Endpoint `/internal/**` không qua Gateway.

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/services/{categoryId}/providers?limit=10` | Public | Danh sách provider đã duyệt ở trang đầu (tương thích cũ); mặc định 10, limit tối đa 12. |
| GET | `/api/services/{categoryId}/providers/page?page=0&limit=10` | Public | Trang provider đã duyệt, gồm `content`, `totalElements`, `totalPages`, `size`, `number`; mặc định 10, limit tối đa 12. |
| GET | `/api/services/providers/search?categoryId=...&q=...&minRating=...&sort=rating&page=0&limit=10` | Public | Tìm kiếm theo từ khóa (tên, mô tả, địa chỉ), điểm đánh giá tối thiểu và danh mục; `sort` hỗ trợ `rating`, `reviews`, `name`; tối đa 12 kết quả/trang. |
| GET | `/api/services/providers/{providerId}` | Public | Chi tiết provider đã duyệt, không bị suspension. |
| GET | `/api/services/{categoryId}/providers/{providerId}` | Public | Provider đã duyệt thuộc category. |
| POST | `/api/customer/profile/avatar` | CUSTOMER | `multipart/form-data` field `file`; upload JPEG/PNG/WebP tối đa 5 MB vào bucket ảnh khách hàng, trả `{imageUrl}`. |
| POST | `/api/provider/applications` | PROVIDER | Tạo provider application với `fullName`, `phoneNumber`, `categoryIds`, `address`, `imageUrl`, `description`; danh sách category không rỗng/không trùng và từng category phải tồn tại, active tại Catalog. Trả hồ sơ riêng có status từng category. |
| GET | `/api/provider/profile` | PROVIDER | Xem hồ sơ của mình, gồm số điện thoại liên hệ và mọi association category với `status`/`rejectionReason`. |
| POST | `/api/provider/profile/image` | PROVIDER | `multipart/form-data` field `file`; upload ảnh hồ sơ JPEG/PNG/WebP tối đa 5 MB, trả `{imageUrl}` để gửi cùng application/update. |
| PUT | `/api/provider/profile` | PROVIDER | Cập nhật `fullName`, `phoneNumber` và các trường hồ sơ; trạng thái về `PENDING`. |
| POST | `/api/provider/profile/categories` | PROVIDER | `{categoryIds:[...]}` đăng ký thêm không giới hạn; category mới `PENDING`, giữ profile/category đã duyệt hoạt động. |
| DELETE | `/api/provider/profile/categories/{categoryId}` | PROVIDER | Rút category đang `PENDING`; trạng thái khác trả conflict. |
| GET | `/api/customer/profile` | CUSTOMER | Xem hồ sơ khách hàng. |
| PUT | `/api/customer/profile` | CUSTOMER | Tạo/cập nhật `{displayName, phoneNumber, defaultAddress, avatarUrl}`; avatar là URL HTTPS tùy chọn. |
| GET | `/api/admin/providers/pending` | ADMIN | Hồ sơ chờ duyệt. |
| GET | `/api/admin/providers/category-requests?status=PENDING&page=0&size=20` | ADMIN | Queue category requests; status mặc định `PENDING`, page size tối đa 100. |
| PATCH | `/api/admin/providers/{providerId}/categories/{categoryId}/approval` | ADMIN | `{decision: APPROVE|REJECT, reason?}`; reason bắt buộc khi reject, audit và outbox cùng transaction. |
| GET | `/api/admin/providers?page=0&size=20` | ADMIN | Danh sách mọi hồ sơ nhà cung cấp, gồm trạng thái duyệt và `suspended`; tối đa 100 hồ sơ/trang. |
| POST | `/api/admin/providers/{identityAccountId}/image` | ADMIN | Upload ảnh JPEG/PNG/WebP tối đa 5 MB cho tài khoản PROVIDER đang hoạt động chưa có hồ sơ; trả `{imageUrl}`. |
| POST | `/api/admin/providers` | ADMIN | ADMIN tạo hộ hồ sơ nhà cung cấp ở trạng thái APPROVED ngay lập tức (`identityAccountId`, `fullName`, `categoryIds`, `address`, `imageUrl`, `description`). |
| PATCH | `/api/admin/providers/{providerId}/approval` | ADMIN | Approve/reject hồ sơ đang `PENDING`, hỗ trợ lưu lý do từ chối `reason`; quyết định, audit và notification outbox cùng transaction. |
| PATCH | `/api/admin/providers/{providerId}/suspension` | ADMIN | Suspend/unsuspend provider profile (`{suspended}`). |
| GET | `/internal/providers/{providerId}?categoryId=...` | Booking API key | Provider đủ điều kiện cho booking. |
| GET | `/internal/profiles/providers/{accountId}/eligibility?categoryId=...` | Catalog API key | Fail-closed eligibility kiểm tra account/profile active, approved và đúng category đã `APPROVED`. |
| POST | `/internal/profiles/providers/{providerId}/rating-reviews` | Review service API key | Nhận rating projection được tiêu thụ từ event `ReviewSubmitted`; duplicate ID là idempotent. |

Profile gọi Identity qua API key riêng để kiểm tra account đang ACTIVE và Catalog qua `PROFILE_CATALOG_API_KEY` để xác minh category active. Migration endpoint chỉ phục vụ import hồ sơ legacy và yêu cầu migration key. Public provider lookup chỉ tính category đã duyệt cùng profile đã duyệt, không suspended.

Response public không để lộ `identityAccountId` hoặc `phoneNumber`; ID account chỉ xuất hiện trong DTO nội bộ cần thiết. Hồ sơ provider cũ có thể chưa có `phoneNumber`. Giao diện gói dịch vụ dùng số từ hồ sơ nếu có, nếu không thì fallback sang số đã đăng ký của tài khoản đăng nhập; giá trị fallback không được ghi vào hồ sơ và không tự chuyển trạng thái duyệt.

Uploads được xác thực theo magic bytes, giới hạn JPEG/PNG/WebP ở 5 MB và cần JWT role tương ứng. Cấu hình dùng chung bucket R2 `doan1` và public base URL của bucket này cho cả customer/provider; token ảnh cần quyền ghi vào bucket đó. Object key cố định theo role (`customers/` hoặc `providers/`) và hash account ID, nên hai loại ảnh không đè lên nhau. Ảnh khách được lưu URL vào trường `avatarUrl` khi lưu profile; provider/admin gửi URL trả về qua các API hồ sơ hiện có.

Khi upload thất bại do R2, `detail` trả mã HTTP và mã lỗi S3 trong danh sách an toàn, kèm hướng dẫn phù hợp cho lỗi xác thực, quyền ghi hoặc bucket không tồn tại. Các lỗi kết nối trả hướng dẫn thử lại/kiểm tra kết nối. API không trả message thô, credentials hoặc stack trace từ R2. Lỗi 5xx tổng quát của Gateway được frontend hiển thị bằng HTTP status và `requestId` nếu hợp lệ để đối chiếu log.
