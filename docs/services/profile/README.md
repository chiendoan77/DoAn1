# Profile Service

## Vai trò và ranh giới

Profile sở hữu hồ sơ customer/provider, duyệt và suspension provider, moderation category theo association, cùng rating projection. Admin thao tác qua Profile API; không có `admin-service`. Chạy port 8085, schema `doan1_profile`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/services/{categoryId}/providers`, `/api/services/providers/**` | Public | Danh sách, tìm kiếm và chi tiết provider đã duyệt, không suspended. |
| `POST /api/provider/applications`, `GET/PUT /api/provider/profile` | PROVIDER | Tạo/cập nhật hồ sơ; thay đổi hồ sơ cần duyệt lại. |
| `POST /api/provider/profile/categories`, `DELETE /api/provider/profile/categories/{categoryId}` | PROVIDER | Gửi danh mục bổ sung hoặc rút yêu cầu đang chờ. |
| `POST /api/provider/profile/image`, `POST /api/admin/providers/{identityAccountId}/image` | PROVIDER, ADMIN tương ứng | Tải ảnh hồ sơ của mình hoặc ảnh cho tài khoản đang được Admin tạo hồ sơ. |
| `GET/PUT /api/customer/profile`, `POST /api/customer/profile/avatar` | CUSTOMER | Hồ sơ và ảnh đại diện của khách hàng. Khi cập nhật, `avatarUrl` có thể trống. Nếu có giá trị, URL phải hợp lệ, dùng HTTPS và có tên máy chủ. Giá trị sai trả 400. |
| `/api/admin/providers/**` | ADMIN | Duyệt/suspend provider, xử lý category requests, tạo hồ sơ hộ và `POST /api/admin/providers/reconciliation` để đối soát sau deploy. |
| `/internal/providers/**`, `/internal/profiles/providers/**` | Service API key | Eligibility cho Booking/Catalog; không qua Gateway. |

Chi tiết route/permission và OpenAPI dev URLs: [API_DOCUMENTATION](../../API_DOCUMENTATION.md).

## Dữ liệu

Profile sở hữu schema `doan1_profile`, Flyway và `ddl-auto: validate`.

| Bảng | Ownership |
|---|---|
| `provider_profiles`, `provider_profile_categories` | Hồ sơ, trạng thái duyệt/suspension và moderation từng category. |
| `customer_profiles` | Tên hiển thị, phone, địa chỉ mặc định và avatar URL tùy chọn. |
| `provider_rating_reviews` | Flyway V10 bổ sung `hidden` và `last_event_at` để giữ trạng thái theo review ID kể cả khi ẩn. |
| `profile_outbox_events` | Quyết định hồ sơ và danh mục gửi Notification, thay đổi đình chỉ gửi Catalog. |
| `admin_audit_logs` | Audit thao tác Admin trên provider/category. |

ID Identity, Catalog và Review chỉ là tham chiếu; không có foreign key hay truy vấn chéo schema. Profile không phụ thuộc Marketplace service/database; legacy import workflow không có trong API đang triển khai.

## Sự kiện

- Tiêu thụ `ReviewSubmitted` để cập nhật rating projection idempotent theo review ID.
- Tiêu thụ `ReviewVisibilityChanged` (queue `profile.review-visibility`): review bị ẩn thì bỏ khỏi trung bình rating, hiện lại thì cộng lại.
- Hai queue dùng chung mốc `occurredAt` của Review, so sánh tới micro giây. Bỏ qua sự kiện cũ hoặc trùng. Nếu trùng thời điểm thì ưu tiên ẩn. Khi đối soát, dùng thời điểm bắt đầu đọc từng trang làm mốc vì API chỉ trả trạng thái hiện tại.
- Khi nâng cấp, các dòng cũ mặc định đang hiện và chưa có mốc sự kiện. Sau khi cập nhật Review và Profile, chạy đối soát qua `POST /api/admin/providers/reconciliation` để bổ sung các review đã ẩn trước V10. Cần đồng bộ đồng hồ giữa các dịch vụ.
- Phát `ProviderDecisionEvent` qua transactional outbox cho quyết định hồ sơ/category; Notification tiêu thụ event.
- `ProviderSuspensionChangedEvent` mang loại `ProviderSuspended` hoặc `ProviderUnsuspended` với routing key `profile.provider.suspension`. Catalog cập nhật trạng thái để lọc gói công khai.

## Quy tắc nghiệp vụ riêng

- Public lookup chỉ trả provider được duyệt, không suspended; eligibility nội bộ còn kiểm tra account ACTIVE và category phù hợp.
- Catalog xác nhận category tồn tại/active. Provider được yêu cầu không giới hạn số category; trạng thái duyệt áp dụng theo từng association. Thêm yêu cầu mới không làm thay đổi association đã duyệt.
- Provider chỉ rút category PENDING; category bị từ chối có thể gửi lại.
- Ảnh khách/provider JPEG, PNG hoặc WebP tối đa 5 MB được upload qua Profile vào một bucket R2 chung `PROFILE_IMAGE_BUCKET` (mặc định `doan1`) với URL gốc `PROFILE_IMAGE_PUBLIC_BASE_URL` và prefix `customers/` hoặc `providers/`. Public provider DTO không lộ account ID/phone.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, API keys `PROFILE_IDENTITY_API_KEY`, `PROFILE_CATALOG_API_KEY`, `PROFILE_REVIEW_API_KEY`, `BOOKING_PROFILE_API_KEY`, `CATALOG_PROFILE_API_KEY`, RabbitMQ và cấu hình R2 image storage. Tham khảo `.env.example` và [Deployment Guide](../../DEPLOYMENT_GUIDE.md); API keys chỉ dùng server-to-server.
