# Kiến trúc hệ thống

## Tổng quan

Nhà Tốt kết nối khách hàng với nhà cung cấp dịch vụ dọn dẹp/sửa chữa, hỗ trợ tìm package, tạo booking và theo dõi các workflow thuộc từng domain. Frontend là Next.js App Router/TypeScript với BFF; backend là Java 21/Spring Boot Maven reactor; MySQL lưu dữ liệu theo schema sở hữu riêng, RabbitMQ chuyển domain events. Local/runtime configuration nằm trong Docker Compose.

## Sơ đồ hệ thống

```mermaid
flowchart LR
    Browser["Customer / Provider / Admin"]
    Frontend["Next.js UI + BFF"]
    Gateway["API Gateway"]

    Identity["Identity"]
    Profile["Profile"]
    Catalog["Catalog"]
    Booking["Booking"]
    Review["Review"]
    Notification["Notification"]
    Backup["Backup Service\n(operational)"]

    RabbitMQ["RabbitMQ"]
    MySQL["One MySQL server\nseparate service schemas"]
    Recovery["Isolated recovery MySQL"]
    R2["R2 object storage"]

    Browser --> Frontend --> Gateway
    Gateway --> Identity
    Gateway --> Profile
    Gateway --> Catalog
    Gateway --> Booking
    Gateway --> Review
    Gateway --> Notification
    Gateway --> Backup

    Profile -->|account status| Identity
    Notification -->|email lookup when enabled| Identity
    Profile -->|rating reconciliation| Review
    Profile -->|category validation| Catalog
    Catalog -->|provider eligibility| Profile
    Booking -->|package/category| Catalog
    Booking -->|provider eligibility| Profile
    Review -->|review eligibility| Booking

    Catalog -->|transactional outbox| RabbitMQ
    Profile -->|transactional outbox| RabbitMQ
    Booking -->|transactional outbox| RabbitMQ
    Review -->|transactional outbox| RabbitMQ
    RabbitMQ --> Notification
    RabbitMQ -->|review submission and visibility| Profile
    RabbitMQ -->|provider suspension| Catalog

    Identity --> MySQL
    Profile --> MySQL
    Catalog --> MySQL
    Booking --> MySQL
    Review --> MySQL
    Notification --> MySQL
    Backup -->|backup account; no domain queries| MySQL
    Backup --> Recovery
    Backup --> R2
    Profile --> R2
```

Mỗi domain service dùng schema riêng trên cùng MySQL server; ứng dụng không truy vấn chéo schema. Backup Service là ngoại lệ vận hành có credential riêng để backup/restore, không thực hiện business query. R2 được Profile dùng cho ảnh; Backup lưu các archive objects theo cấu hình riêng.

## Thành phần và ownership

| Thành phần | Trách nhiệm / ranh giới |
|---|---|
| Identity | Credential, role, account status/audit và token lifecycle. |
| Profile | Customer/provider profiles, approval/suspension, category decisions và rating projection. |
| Catalog | Category, package, giá, moderation/history và package outbox. |
| Booking | Booking status, ownership/snapshots, slot/quota checks và Booking outbox. |
| Review | Review content/edit/moderation, Booking eligibility call và Review outbox. |
| Notification | Event consumers và in-app inbox; SMTP là opt-in. |
| API Gateway | Edge routing/JWT verification; không sở hữu domain state. |
| Backup Service | Operational full backup/binlog archive/PITR; không phải business microservice. |
| Frontend | BFF gọi Gateway; không chứa API key hoặc truy cập service database. |

Chi tiết route/permission và OpenAPI nằm ở [API_DOCUMENTATION](./API_DOCUMENTATION.md); owner và table chính nằm trong README từng [service](./services).

## Quyết định kiến trúc và giới hạn

- Ranh giới dựa trên ownership/business workflow, không tạo service theo role/UI. Admin là role; Marketplace chỉ là frontend grouping. `marketplace-service` và `payment-service` đã bị loại bỏ theo DEC-018/019.
- Service chỉ ghi dữ liệu mình sở hữu. Giao tiếp đồng bộ dùng REST/DTO; không chia sẻ entity/repository, foreign key hoặc transaction xuyên service. CI kiểm tra tham chiếu schema chéo trong source và migration của domain services bằng `scripts/check-no-cross-schema.sh`.
- API Gateway là public HTTP entry. Gateway xác minh JWT RS256/issuer/audience; service owner vẫn kiểm tra role và ownership. API keys chỉ dùng nội bộ server-to-server.
- Catalog, Profile, Booking và Review lưu event trong transactional outbox; RabbitMQ delivery có thể lặp nên consumers deduplicate/idempotent. Payment lifecycle, event và saga chưa tồn tại.
- Booking chặn slot overlap theo `[scheduledAt, endAt)` và giới hạn hai booking đang mở/customer/category; timezone/boundary policy và complaint workflow còn mở.
- OpenAPI/Swagger UI chỉ bật trong profile `dev`. Compose local không phải production deployment.
- Backup Service ở Maven reactor để dùng chung build, CI và image pipeline; đây là thành phần vận hành, không sở hữu nghiệp vụ booking/provider.

## Luồng chi tiết

- [Authentication](./architecture/authentication-flow.md)
- [Booking](./architecture/booking-flow.md)
- [Service communication](./architecture/communication-flow.md)
- [Deployment](./architecture/deployment-architecture.md)
- [Service boundaries](./architecture/service-architecture.md)
- [System context](./architecture/system-context.md)
- [Decisions](./DECISIONS.md)
