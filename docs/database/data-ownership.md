# Data ownership

MySQL là một server dùng chung; mỗi domain service có schema và DB username riêng. Init script cấp từng service user quyền `ALL` trên đúng schema của owner để service tự chạy Flyway, không cấp quyền chéo schema. Không có truy vấn hoặc foreign key xuyên service.

Backend CI chạy `bash scripts/check-no-cross-schema.sh` để phát hiện tên schema domain khác được tham chiếu trực tiếp trong source Java hoặc Flyway migrations. `backup-service` không nằm trong kiểm tra này vì vai trò vận hành cần đọc nhiều schema để sao lưu; nó không thực hiện business query.

| Schema / DB user | Owner | Dữ liệu chính |
|---|---|---|
| `doan1_identity` / `IDENTITY_DB_USERNAME` | Identity | `accounts`, `account_status_history`, `refresh_tokens`, `password_reset_tokens`. |
| `doan1_profile` / `PROFILE_DB_USERNAME` | Profile | `provider_profiles`, `provider_profile_categories`, `customer_profiles`, `provider_rating_reviews`, `profile_outbox_events`, `admin_audit_logs`. |
| `doan1_catalog` / `CATALOG_DB_USERNAME` | Catalog | `categories`, `category_history`, `service_packages`, `package_history`, `outbox_events`, `provider_suspensions` (bản sao trạng thái đình chỉ từ Profile). |
| `doan1_booking` / `BOOKING_DB_USERNAME` | Booking | `bookings`, `booking_creation_locks`, `booking_outbox_events`. |
| `doan1_review` / `REVIEW_DB_USERNAME` | Review | `reviews`, `review_outbox_events`, `admin_audit_logs`. |
| `doan1_notification` / `NOTIFICATION_DB_USERNAME` | Notification | `notifications` inbox với unique event ID. |

`backup-service` không sở hữu business schema; nó dùng `MYSQL_BACKUP_USERNAME` riêng để backup các schema và archive binlogs. Account này có read/metadata/binlog privileges trên nhiều schema vì chức năng backup, nhưng không dùng để query hoặc mutate domain data.

Payment service/schema đã bị loại bỏ; Marketplace là nhóm màn hình frontend, không phải database owner. Booking/Review IDs và các account/provider/category/package IDs ở schema khác là references/snapshots; dữ liệu authoritative được xác minh qua API/DTO hoặc projection event.

| Dữ liệu chưa có owner/schema | Giới hạn |
|---|---|
| Complaint workflow | Chưa xác nhận; không tạo bảng/API theo giả định. |
| Payment transaction/provider attempts | Lifecycle deferred; không có schema. |
| Booking status history riêng / reschedule | Chưa triển khai. |

Xem [database overview](./database-overview.md) và [entity relationships](./entity-relationship.md). MySQL account isolation đã được runtime-test cho Identity schema; các user còn lại và nâng cấp volume hiện hữu chưa được kiểm thử runtime.
