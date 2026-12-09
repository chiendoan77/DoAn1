# Profile Service

Profile sở hữu hồ sơ khách hàng, hồ sơ nhà cung cấp, trạng thái duyệt/suspension và rating projection; Admin thao tác qua endpoint của service này, không có `admin-service`. Chạy mặc định ở port 8085 với schema riêng `doan1_profile`.

Provider profile cũ được import từ Marketplace qua API nội bộ khi Profile DB chưa có hồ sơ. Profile không truy cập DB Marketplace. Customer profile lưu tên hiển thị, điện thoại, địa chỉ mặc định và URL ảnh đại diện tùy chọn. Ảnh khách/provider được upload qua API Profile vào cùng bucket R2 `doan1`, phân biệt bằng prefix object `customers/` và `providers/`; không dùng credentials của Backup service.

Profile tra trạng thái account qua Identity và phục vụ provider lookup/eligibility cho Booking/Catalog. Review service phát `ReviewSubmitted`; rating projection được cập nhật theo review ID để xử lý lặp an toàn.

Catalog xác minh danh mục cho hồ sơ và yêu cầu đăng ký mới qua API nội bộ có key riêng. Provider có thể đăng ký không giới hạn category; moderation theo từng association, không làm profile/category đã duyệt bị ẩn khi thêm yêu cầu mới. Profile ghi quyết định duyệt hồ sơ và danh mục vào audit và transactional outbox để Notification thông báo kết quả.

Schema được quản lý bằng Flyway, Hibernate `ddl-auto: validate`. Xem [API](./API.md), [database](./DATABASE.md), [architecture](./ARCHITECTURE.md).
