# Quan hệ dữ liệu (khái niệm)

Sơ đồ biểu diễn ownership và liên kết logic, không phải physical ERD. Mọi đường giữa service là API/DTO, ID reference/snapshot hoặc RabbitMQ event; không phải database join/FK.

```mermaid
flowchart LR
    subgraph Identity["Identity schema"]
        Account["accounts"]
    end
    subgraph Profile["Profile schema"]
        Customer["customer_profiles"]
        Provider["provider_profiles"]
        Categories["provider_profile_categories"]
        Rating["provider_rating_reviews"]
        ProfileOutbox["profile_outbox_events"]
    end
    subgraph Catalog["Catalog schema"]
        Category["categories"]
        Package["service_packages"]
        CatalogOutbox["outbox_events"]
        Suspension["provider_suspensions"]
    end
    subgraph Booking["Booking schema"]
        BookingRecord["bookings\n(package/participant snapshots)"]
        BookingOutbox["booking_outbox_events"]
    end
    subgraph Review["Review schema"]
        ReviewRecord["reviews"]
        ReviewOutbox["review_outbox_events"]
    end
    subgraph Notification["Notification schema"]
        Inbox["notifications"]
    end

    Account -. "account ID reference" .-> Customer
    Account -. "account ID reference" .-> Provider
    Provider -. "provider ID reference" .-> Package
    Category -->|category_id FK| Package
    Category -. "category code; no FK" .-> Categories
    Package -. "package ID + immutable snapshot" .-> BookingRecord
    Provider -. "provider reference/snapshot" .-> BookingRecord
    Account -. "customer reference/snapshot" .-> BookingRecord
    BookingRecord -. "eligibility checked by Booking API" .-> ReviewRecord
    ReviewRecord --> ReviewOutbox
    ReviewOutbox -. "ReviewSubmitted and ReviewVisibilityChanged" .-> Rating
    ProfileOutbox -. "ProviderSuspended and ProviderUnsuspended" .-> Suspension
    CatalogOutbox -. "package lifecycle events" .-> Inbox
    ProfileOutbox -. "provider and category decisions" .-> Inbox
    BookingOutbox -. "completion/cancellation events" .-> Inbox
```

`BookingStatusHistory`, payment transactions, complaint records và reschedule entities chưa có schema triển khai. Booking lưu package/category/participant snapshots để lịch sử không đổi theo dữ liệu hiện tại. Review content thuộc Review; rating projection thuộc Profile. Không tạo FK vật lý xuyên service.
