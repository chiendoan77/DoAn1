# Booking database

Booking sở hữu schema `doan1_booking`; provider/customer IDs là tham chiếu/snapshot, không có foreign key xuyên service.

| Bảng | Dữ liệu chính |
|---|---|
| `bookings` | Customer account ID, provider profile/account ID, tên snapshot hai bên, category ID/name, package ID/name/price/duration snapshot, scheduled_at, end_at, địa chỉ, mô tả, status, cancel_reason, version, thời điểm tạo. |
| `booking_outbox_events` | Event ID, booking ID, event type, exchange_name, routing_key, payload, trạng thái publish và timestamp; chứa `BookingCompleted` và `BookingCancelled`. |

Flyway quản lý schema từ V1 đến V5 (`V5__add_booking_end_at_and_cancel_status.sql`); Hibernate dùng `ddl-auto: validate`. Đã có index cho slot overlap (`idx_bookings_provider_slot`) và quota category (`idx_bookings_customer_category_status`). Booking giữ các ID tham chiếu và snapshot, không có foreign key xuyên service. Review service truy vấn eligibility qua API nội bộ.
