# Catalog API

Public API qua Gateway; provider/Admin routes yêu cầu JWT đúng role. Package response có `id`, `providerId`, `categoryId`, `name`, `description`, `price`, `durationMinutes`, `providerPhone`, `status`, `rejectionReason`, `version`, `createdAt`, `updatedAt`.

| Method | Path | Quyền | Mục đích |
|---|---|---|---|
| GET | `/api/catalog/categories`, `/api/services/categories` | Public | Danh mục đang active, sắp theo `displayOrder`; alias thứ hai giữ tương thích Gateway route cũ. |
| GET | `/api/catalog/categories/{id}` | Public | Chi tiết danh mục active. |
| GET | `/api/admin/categories` | ADMIN | Tất cả danh mục, gồm cả danh mục inactive. |
| POST | `/api/admin/categories` | ADMIN | Tạo danh mục `{id, name, description, icon, displayOrder}`; `id` là slug duy nhất 3–40 ký tự, chữ thường/số/dấu gạch ngang. |
| PUT | `/api/admin/categories/{id}` | ADMIN | Cập nhật name, description, icon và displayOrder; không đổi ID. |
| PATCH | `/api/admin/categories/{id}/active` | ADMIN | `{active, reason?}`; lý do bắt buộc khi tắt, lưu category history. |
| GET | `/api/admin/categories/{id}/history` | ADMIN | Lịch sử tạo/sửa/bật/tắt và lý do. |
| GET | `/api/catalog/packages` | Public | Browse/filter theo category, `providerId`, text, price range, paging/sort; chỉ packages APPROVED. |
| GET | `/api/catalog/packages/{id}` | Public | Package APPROVED. |
| POST | `/api/provider/packages` | PROVIDER | Tạo package DRAFT; yêu cầu provider approved/active. |
| GET | `/api/provider/packages` | PROVIDER | Danh sách package của account hiện tại. |
| GET | `/api/provider/packages/{id}` | PROVIDER owner | Chi tiết package của mình. |
| PUT | `/api/provider/packages/{id}` | PROVIDER owner | Cập nhật package, body gồm `expectedVersion`; sửa APPROVED cần duyệt lại. |
| DELETE | `/api/provider/packages/{id}?expectedVersion=...` | PROVIDER owner | Archive package, trả 204. |
| POST | `/api/provider/packages/{id}/submit` | PROVIDER owner | Body `{ "expectedVersion": n }`, gửi duyệt. |
| GET | `/api/admin/packages` | ADMIN | Tìm/lọc packages. |
| GET | `/api/admin/packages/pending` | ADMIN | Queue chờ duyệt. |
| GET | `/api/admin/packages/{id}` | ADMIN | Chi tiết package. |
| POST | `/api/admin/packages/{id}/approve` | ADMIN | Body `{ "expectedVersion": n }`. |
| POST | `/api/admin/packages/{id}/reject` | ADMIN | Header `If-Match: n`; body `{ "reason": "..." }`. |
| GET | `/api/admin/packages/{id}/history` | ADMIN | Moderation/history actions. |
| POST | `/api/admin/packages/{id}/deactivate` | ADMIN | Body `{ "expectedVersion": n }`. |
| GET | `/internal/catalog/packages/{id}` | Booking API key | Trả package chỉ khi APPROVED và category còn active; không qua Gateway. |
| GET | `/internal/categories/{id}` | Profile API key | Trả `{id, name, active}` kể cả danh mục inactive; không qua Gateway. |

`price` là VND nguyên số, `providerPhone` bắt buộc. Stale `expectedVersion` trả conflict. Category IDs là string codes, không phải UUID.

Trong giao diện provider, `providerPhone` ưu tiên lấy từ `GET /api/provider/profile`; nếu hồ sơ cũ chưa có số thì dùng số điện thoại của tài khoản đăng nhập. Số được hiển thị chỉ đọc và gửi trong body tạo/cập nhật package. Fallback chỉ dùng cho request giao diện, không tự ghi vào hồ sơ hoặc làm thay đổi trạng thái duyệt.

Body tạo/cập nhật gói không hợp lệ trả HTTP 400 theo Problem Detail, gồm `detail` và map `errors` theo tên field để client hiển thị lỗi cụ thể, ví dụ `{ "detail": "Vui lòng kiểm tra lại thông tin gói dịch vụ.", "errors": { "providerPhone": "Số điện thoại cần 8-15 chữ số." } }`.

Internal package lookup uses `CATALOG_BOOKING_API_KEY`, which must match Booking's `BOOKING_CATALOG_API_KEY`; Booking uses this contract when creating a booking and stores package/price snapshots. Internal category lookup uses `PROFILE_CATALOG_API_KEY` in both Profile and Catalog.
