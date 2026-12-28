# Profile Service

## Vai trò và ranh giới

Profile sở hữu hồ sơ customer/provider, duyệt và suspension provider, moderation category theo association, cùng rating projection. Admin thao tác qua Profile API; không có `admin-service`. Chạy port 8085, schema `doan1_profile`.

## API chính

| Method / route | Quyền | Mục đích |
|---|---|---|
| `GET /api/services/**/providers`, `/api/services/providers/**` | Public | Danh sách, tìm kiếm và chi tiết provider đã duyệt, không suspended. |
| `POST /api/provider/applications`, `GET/PUT /api/provider/profile` | PROVIDER | Tạo/cập nhật hồ sơ; thay đổi hồ sơ cần duyệt lại. |
| `POST/DELETE /api/provider/profile/categories` | PROVIDER | Yêu cầu thêm category hoặc rút yêu cầu đang PENDING. |
| `GET/PUT /api/customer/profile`, `POST /api/customer/profile/avatar` | CUSTOMER | Profile customer và ảnh đại diện. |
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
| `profile_outbox_events` | Quyết định provider/category để phát notification. |
| `admin_audit_logs` | Audit thao tác Admin trên provider/category. |

ID Identity, Catalog và Review chỉ là tham chiếu; không có foreign key hay truy vấn chéo schema. Profile không phụ thuộc Marketplace service/database; legacy import workflow không có trong API đang triển khai.

## Sự kiện

Khi gửi hoặc nộp lại hồ sơ, Profile ghi `ProviderSubmitted` vào outbox. Mỗi yêu cầu thêm danh mục phát `ProviderCategoryRequested`, khi rút phát `ProviderCategoryWithdrawn`. Notification dùng các sự kiện này cùng các quyết định duyệt và từ chối để cập nhật số việc chờ. `GET /api/admin/providers/pending-counts` yêu cầu ADMIN, trả về `providers` là số hồ sơ PENDING và `categories` là số danh mục PENDING trên hồ sơ APPROVED.

- Tiêu thụ `ReviewSubmitted` để cập nhật rating projection idempotent theo review ID.
- Tiêu thụ `ReviewVisibilityChanged` (queue `profile.review-visibility`): review bị ẩn thì bỏ khỏi trung bình rating, hiện lại thì cộng lại.
- Hai queue dùng chung mốc `occurredAt` của Review, so sánh tới micro giây. Bỏ qua sự kiện cũ hoặc trùng. Nếu trùng thời điểm thì ưu tiên ẩn. Khi đối soát, dùng thời điểm bắt đầu đọc từng trang làm mốc vì API chỉ trả trạng thái hiện tại.
- Khi nâng cấp, các dòng cũ mặc định đang hiện và chưa có mốc sự kiện. Sau khi cập nhật Review và Profile, chạy đối soát qua `POST /api/admin/providers/reconciliation` để bổ sung các review đã ẩn trước V10. Cần đồng bộ đồng hồ giữa các dịch vụ.
- Phát `ProviderDecisionEvent` qua transactional outbox cho quyết định hồ sơ/category; Notification tiêu thụ event.
- Phát `ProviderSuspensionChanged` (routing key `profile.provider.suspension`) khi Admin khóa hoặc mở khóa provider; Catalog tiêu thụ để ẩn package công khai.

## Quy tắc nghiệp vụ riêng

- Public lookup chỉ trả provider được duyệt, không suspended; eligibility nội bộ còn kiểm tra account ACTIVE và category phù hợp.
- Catalog xác nhận category tồn tại/active. Provider được yêu cầu không giới hạn số category; trạng thái duyệt áp dụng theo từng association. Thêm yêu cầu mới không làm thay đổi association đã duyệt.
- Provider chỉ rút category PENDING; category bị từ chối có thể gửi lại.
- Ảnh khách/provider JPEG, PNG hoặc WebP tối đa 5 MB được upload qua Profile vào R2 bucket `doan1`, với prefix `customers/` hoặc `providers/`. Public provider DTO không lộ account ID/phone.

## Cấu hình

Environment gồm DB credentials, `JWT_PUBLIC_KEY_BASE64`, API keys `PROFILE_IDENTITY_API_KEY`/`PROFILE_CATALOG_API_KEY`, RabbitMQ và cấu hình R2 image storage. Tham khảo `.env.example` và [Deployment Guide](../../DEPLOYMENT_GUIDE.md); API keys chỉ dùng server-to-server.
