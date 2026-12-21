# Catalog Service

## Vai trò và ranh giới

Catalog sở hữu category codes/metadata/active state, category history, service packages, giá VND và moderation package. Chạy port 8086, schema `doan1_catalog`. Profile eligibility được kiểm tra qua Profile API; Catalog không truy cập database Profile.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/catalog/categories`, `/api/services/categories` | Public | Category đang active; alias giữ tương thích. |
| `/api/catalog/packages`, `/api/catalog/packages/{id}` | Public | Browse/detail package APPROVED. |
| `/api/provider/packages/**` | PROVIDER owner | Tạo, sửa, xóa package `DRAFT`/`REJECTED` và submit package. |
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

Package lifecycle được ghi vào outbox cùng transaction với thay đổi package. Catalog tiêu thụ `ProviderSuspensionChanged` từ queue `catalog.provider-suspension` và giữ bản sao trạng thái khóa trong bảng `provider_suspensions`; package của provider đang bị khóa không hiển thị ở API công khai. Catalog phát `PackageEvent` qua durable exchange `doan1.events`; publisher confirm/mandatory return dùng để quyết định publish state. Notification deduplicates theo event ID; delivery là at-least-once.

## Quy tắc nghiệp vụ riêng

- Category ID là code/slug 3–40 ký tự, không phải UUID. Category inactive bị ẩn khỏi browse và chặn package/booking mới; dữ liệu cũ không bị đổi.
- Package mới là `DRAFT`; submit đưa vào moderation. Sửa package APPROVED cần duyệt lại; provider chỉ xóa được package `DRAFT` hoặc `REJECTED`; package đã duyệt chỉ được Admin deactivate thành `INACTIVE`.
- Chỉ package APPROVED được browse và booking. `expectedVersion`/`If-Match` ngăn ghi đè dữ liệu cũ; giá lưu VND nguyên số.
- Catalog xác nhận provider eligibility qua Profile API.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, API keys `CATALOG_PROFILE_API_KEY`/`CATALOG_BOOKING_API_KEY`, key nhận từ Profile `PROFILE_CATALOG_API_KEY`, và RabbitMQ. Xem `.env.example`/[Deployment Guide](../../DEPLOYMENT_GUIDE.md).
