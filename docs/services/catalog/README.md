# Catalog Service

## Vai trò và ranh giới

Catalog sở hữu category codes/metadata/active state, category history, service packages, giá VND và moderation package. Chạy port 8086, schema `doan1_catalog`. Profile eligibility được kiểm tra qua Profile API; Catalog không truy cập database Profile.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/catalog/categories`, `/api/services/categories` | Public | Category đang active; alias giữ tương thích. |
| `/api/catalog/packages`, `/api/catalog/packages/{id}` | Public | Browse/detail package APPROVED. |
| `/api/provider/packages/**` | PROVIDER owner | Tạo, sửa, gửi duyệt bản nháp và lưu trữ gói `DRAFT`/`REJECTED`. |
| `GET /api/admin/packages/{id}/history` | ADMIN | Tra lịch sử bằng mã gói, bao gồm gói đã lưu trữ. |
| `/api/admin/categories/**`, `/api/admin/packages/**` | ADMIN | Category CRUD/history và package moderation. |
| `GET /internal/catalog/packages/{id}` | Booking API key | Package hợp lệ cho booking. |
| `GET /internal/categories/{id}` | Profile API key | Category metadata/active state. |

Route contracts và OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Catalog sở hữu schema `doan1_catalog`, quản lý bằng Flyway; Hibernate `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `categories`, `category_history` | Category codes/metadata, activation và Admin history. |
| `service_packages`, `package_history` | Package, giá, status/version và workflow history. |
| `outbox_events` | Package event JSON, routing metadata, retry/publish state. |
| `provider_suspensions` | Bản sao trạng thái khóa provider, cập nhật từ event của Profile. |

Provider/account IDs là tham chiếu; không có foreign key tới Profile.

## Sự kiện

`PackageEvent` giữ `providerId` của hồ sơ và bổ sung `providerAccountId` từ `ServicePackage.ownerAccountId`. Notification dùng mã tài khoản để gửi kết quả kiểm duyệt gói cho chủ sở hữu theo [DEC-012](../../DECISIONS.md#dec-012--domain-events-qua-transactional-outbox). DTO công khai của gói giữ nguyên.

Package lifecycle được ghi vào outbox cùng transaction với thay đổi package. Catalog tiêu thụ `ProviderSuspensionChangedEvent` từ queue `catalog.provider-suspension` và giữ bản sao trạng thái khóa trong bảng `provider_suspensions`; package của provider đang bị khóa không hiển thị ở API công khai. Catalog phát `PackageEvent` qua durable exchange `doan1.events`; publisher confirm/mandatory return dùng để quyết định publish state. Notification deduplicates theo event ID; delivery là at-least-once.

## Quy tắc nghiệp vụ riêng

- Category ID là code/slug 3–40 ký tự, không phải UUID. Category inactive bị ẩn khỏi browse và chặn package/booking mới; dữ liệu cũ không bị đổi.
- Gói mới là `DRAFT`. Chỉ bản nháp được gửi duyệt. Sửa gói bị từ chối đưa về bản nháp. Sửa gói đã duyệt cần duyệt lại. Chỉ Admin được ngừng hoạt động gói đã duyệt.
- Chỉ package APPROVED được browse và booking. `expectedVersion`/`If-Match` ngăn ghi đè dữ liệu cũ; giá lưu VND nguyên số.
- Catalog xác nhận provider eligibility qua Profile API.

### Lưu trữ gói theo DEC-010

| Trạng thái khi chủ sở hữu gửi DELETE đúng phiên bản | Trước V4 | Từ V4 |
|---|---|---|
| `DRAFT` | 204, xóa dòng | 204, lưu trữ bản nháp |
| `REJECTED` | 204, xóa dòng | 204, lưu trữ và giữ lý do từ chối |
| `PENDING_APPROVAL` | 409 | 409, giữ nguyên hồ sơ chờ duyệt |
| `APPROVED` | 409 | 409, Admin có thể ngừng hoạt động bằng thao tác riêng |
| `INACTIVE` | 409 | 409, không lưu trữ bằng DELETE |

Flyway [V4](../../../back-end/catalog-service/src/main/resources/db/migration/V4__archive_service_packages.sql) thêm `service_packages.archived_at` mặc định NULL. Không thay đổi trạng thái hoặc phiên bản cũ. Dùng phiên bản Catalog hiểu V4 cho mọi tiến trình trước khi cho phép lưu trữ. Bản ứng dụng cũ bỏ qua cột này nên có thể hiển thị hoặc sửa lại gói đã lưu trữ.

Khi lưu trữ, Catalog giữ nội dung gói và cập nhật `updated_at`, `archived_at` và phiên bản. Cùng giao dịch, `package_history` ghi `DELETED`, `actor_id` là mã tài khoản chủ sở hữu và `package_version` là phiên bản sau cập nhật. Lỗi ghi lịch sử làm hủy cả giao dịch. Không phát sự kiện ngừng hoạt động. Bộ lọc Hibernate áp dụng cho các truy vấn gói, kể cả tính tổng khi phân trang. Truy vấn SQL trực tiếp phải xét `archived_at`.

Trong **Kiểm duyệt gói dịch vụ**, nhập đủ UUID vào ô tìm kiếm và chọn **Tra lịch sử theo mã** khi gói không còn trong danh sách. Admin có thể tra cả lịch sử xóa cứng trước V4 nếu còn hành động `DELETED`. Không có thao tác tự phục hồi. Xem [quy trình điều tra](../../BACKUP_RECOVERY.md#điều-tra-gói-dịch-vụ-không-còn-hiển-thị).

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, API keys `CATALOG_PROFILE_API_KEY`/`CATALOG_BOOKING_API_KEY`, key nhận từ Profile `PROFILE_CATALOG_API_KEY`, và RabbitMQ. Xem `.env.example`/[Deployment Guide](../../DEPLOYMENT_GUIDE.md).

`CATALOG_BOOKING_API_KEY` phải trùng `BOOKING_CATALOG_API_KEY` bên Booking. `CATALOG_PROFILE_API_KEY` và `PROFILE_CATALOG_API_KEY` bảo vệ hai chiều gọi khác nhau.
