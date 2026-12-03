# Booking database

Booking sở hữu schema `doan1_booking`; provider/customer IDs là tham chiếu/snapshot, không có foreign key xuyên service.

| Bảng | Dữ liệu chính |
|---|---|
| `bookings` | Customer account ID, provider profile/account ID, tên snapshot hai bên, category ID/name, package ID/name/price/duration snapshot, scheduled_at, end_at, địa chỉ, mô tả, status, cancel_reason, Admin review actor/time, version, thời điểm tạo. |
| `booking_creation_locks` | Khóa serialize việc tạo booking theo customer/category quota và provider schedule; unique `(scope_type, scope_id, scope_key)`. Rows được giữ để lần đặt tiếp theo khóa cùng scope. |
| `booking_outbox_events` | Event ID, booking ID, event type, exchange_name, routing_key, payload, trạng thái publish và timestamp; chứa `BookingCompleted` và `BookingCancelled`. |

Flyway quản lý schema từ V1 đến V8 (`V6__add_pending_admin_review_booking_status.sql` tăng độ dài status; `V7__create_booking_creation_lock_table.sql` thêm lock scopes; V8 tăng độ dài category ID và lock key từ 32 lên 40); Hibernate dùng `ddl-auto: validate`. Đã có index cho slot overlap (`idx_bookings_provider_slot`) và quota category (`idx_bookings_customer_category_status`). Pessimistic row locks serialize writes cho cùng customer/category và provider schedule. Booking giữ các ID tham chiếu và snapshot, không có foreign key xuyên service. Review service truy vấn eligibility qua API nội bộ.
