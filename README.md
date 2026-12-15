> [AGENTS.md](AGENTS.md) là hướng dẫn dành cho AI agent, không phải tài liệu sản phẩm.

# Nhà Tốt

[![Backend CI](https://github.com/chiendoan77/DoAn1/actions/workflows/backend.yml/badge.svg?branch=main)](https://github.com/chiendoan77/DoAn1/actions/workflows/backend.yml)
[![Frontend and Docker CI](https://github.com/chiendoan77/DoAn1/actions/workflows/frontend-and-docker.yml/badge.svg?branch=main)](https://github.com/chiendoan77/DoAn1/actions/workflows/frontend-and-docker.yml)

Nhà Tốt là nền tảng web giúp khách hàng tìm package dọn dẹp/sửa chữa và đặt lịch với nhà cung cấp. Admin xử lý kiểm duyệt theo service sở hữu workflow; frontend dùng Next.js, backend dùng Java/Spring Boot, MySQL và RabbitMQ.

## Ảnh giao diện

| Trang chủ | Duyệt dịch vụ |
|---|---|
| ![Trang chủ](docs/screenshots/home.png) | ![Duyệt dịch vụ](docs/screenshots/service-category.png) |

## Cấu trúc repository

```text
DoAn1/
├── back-end/          # Maven reactor: Gateway, module dùng chung và service
├── front-end/         # Giao diện Next.js và BFF
├── docker/            # Compose, khởi tạo MySQL và observability
├── docs/              # Kiến trúc, API, service và vận hành
├── scripts/           # Tạo khóa và kiểm tra repository
├── docker-compose.yml
└── Makefile
```

## Kiến trúc

```mermaid
flowchart LR
    Browser --> Web["Next.js UI + BFF"] --> Gateway["API Gateway"]
    Gateway --> Domain["Identity · Profile · Catalog · Booking · Review · Notification"]
    Gateway --> Backup
    Domain --> MySQL["MySQL: schema riêng theo service"]
    Outbox["Catalog · Profile · Booking · Review"] --> RabbitMQ --> Notification
    RabbitMQ --> Profile
    Backup --> Recovery["MySQL recovery"]
    Backup --> R2["R2 storage"]
```

## Services

| Thành phần | Cổng local | Trách nhiệm |
|---|---:|---|
| Frontend | 3000 | Giao diện và BFF |
| API Gateway | 8080 | Điểm vào API, routing và xác minh JWT |
| Identity | 8081 | Tài khoản, role và phiên đăng nhập |
| Booking | 8083 | Đặt lịch, trạng thái và snapshot |
| Profile | 8085 | Hồ sơ customer/provider và rating projection |
| Catalog | 8086 | Category, package và moderation |
| Notification | 8087 | Inbox và xử lý domain events |
| Review | 8088 | Review, chỉnh sửa và moderation |
| Backup | 8090 (nội bộ) | Backup, archive và phục hồi PITR |

Các host port của ứng dụng chỉ bind loopback trong Compose; Backup không publish port ra host. MySQL/RabbitMQ không phải public API. Gateway là điểm vào HTTP cho client.

## Chạy nhanh

Linux/macOS hoặc Git Bash/WSL:

```sh
cp .env.example .env
make keys
# Dán hai dòng khóa vào .env và thay mọi giá trị change_me_*.
docker compose up --build
```

Trên PowerShell, xem cách tạo JWT key trong [hướng dẫn bảo mật](docs/SECURITY.md). Không commit `.env`; cấu hình này chỉ dành cho local development.

## Tài liệu

- [Đóng góp](CONTRIBUTING.md) · [Mục lục tài liệu](docs/README.md) · [Trạng thái hiện tại](docs/DEVELOPMENT_STATUS.md) · [Hạn chế đã biết](docs/KNOWN_LIMITATIONS.md)
- [Security policy](SECURITY.md) · [Hướng dẫn bảo mật](docs/SECURITY.md)
- [API reference](docs/API_DOCUMENTATION.md) · [Hướng dẫn tích hợp API](docs/API_INTEGRATION_GUIDE.md)
- [Hướng dẫn phát triển](docs/DEVELOPMENT_GUIDE.md) · [Hướng dẫn triển khai](docs/DEPLOYMENT_GUIDE.md)
- [Giấy phép MIT](LICENSE)
