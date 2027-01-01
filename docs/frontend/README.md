# Frontend

## Vai trò và ranh giới

Ứng dụng giao diện dùng Next.js App Router, React và TypeScript trong `front-end/`. `src/app/` sở hữu route và BFF; `src/features/` chứa giao diện theo chức năng. Frontend gọi API Gateway qua BFF, không truy cập database, cổng microservice hay `/internal/**`. UI gating theo role chỉ hỗ trợ trải nghiệm; backend service sở hữu workflow vẫn xác thực role và resource ownership.

Marketplace là tên nhóm trải nghiệm duyệt/tìm dịch vụ, không phải service hay API owner. Màn hình hiện thuộc các feature `home`, `catalog` và `provider`. Category/package thuộc Catalog; hồ sơ và provider thuộc Profile; booking thuộc Booking; review thuộc Review; tài khoản thuộc Identity; inbox thuộc Notification.

## Cấu trúc

Xem [sơ đồ thư mục và hướng dẫn tìm mã](../../front-end/README.md#cấu-trúc-thư-mục). Ba nhóm `(public)` cho duyệt dịch vụ, `(auth)` cho xác thực và `(personal)` cho tài khoản, lịch hẹn và thông báo cùng dùng layout gốc. Tên nhóm được bỏ qua trong URL. Admin và nhà cung cấp giữ nguyên các đường dẫn `/admin/*` và `/provider-dashboard/*`.

| Thư mục | Trách nhiệm |
|---|---|
| `front-end/src/app/` | Route, layout và route handlers của Next.js. |
| `front-end/src/app/api/backend/[...path]/` | BFF chuyển tiếp API request tới Gateway và quản lý session cookie. |
| `front-end/src/features/` | [MVVM theo tính năng](../../front-end/README.md#mvvm-theo-tính-năng) cho `account`, `admin`, `auth`, `booking`, `catalog`, `home`, `notifications` và `provider`. |
| `front-end/src/shared/` | Model và ViewModel dùng chung, UI, components, hooks, layout và session state. |
| `front-end/src/lib/client/` | HTTP client gọi BFF từ trình duyệt. |
| `front-end/src/lib/server/` | Xác minh phiên, làm mới token, xử lý IP và tải danh mục trên máy chủ. |
| `front-end/src/proxy.ts` | Kiểm tra phiên và chuyển hướng theo vai trò khi vào trang. |
| `front-end/e2e/` | Playwright mock E2E và full-stack E2E với backend thật. |

## Phạm vi giao diện hiện tại

- **Public:** landing page, duyệt category/package, tìm và xem provider.
- **Customer:** đăng ký/xác minh email, đăng nhập, quản lý profile/avatar, tạo và xem booking, hủy booking theo trạng thái, gửi review sau khi booking hoàn tất, xem notification.
- **Provider:** đăng ký application, quản lý profile/category và package, cập nhật trạng thái booking được phân công.
- **Admin:** quản lý tài khoản (`/admin/accounts`), duyệt/quản lý provider (`/admin/providers`), category (`/admin/categories`) và package (`/admin/packages`), xem và quyết định booking chờ duyệt (`/admin/bookings`), moderation review (`/admin/reviews`), sao lưu/diễn tập/PITR/so sánh dữ liệu (`/admin/backups`). Dùng sidebar cố định trên desktop và menu mobile (`src/app/admin/layout.tsx`).

Đây là phạm vi đã có trong giao diện; xem [trạng thái phát triển](../DEVELOPMENT_STATUS.md) và [yêu cầu tổng hợp](../requirements/README.md) để phân biệt chức năng đã kiểm chứng với yêu cầu chưa triển khai. Payment transaction UI và complaint workflow chưa được triển khai; Payment lifecycle/saga đang deferred. Chi tiết route, quyền và API contract nằm trong [API reference](../API_DOCUMENTATION.md).

## Tích hợp API và phiên

- Browser gọi `/api/backend/{path}`; BFF chuyển request tới API Gateway (`API_GATEWAY_URL`, mặc định `http://localhost:8080`). BFF hỗ trợ GET, POST, PUT, PATCH và DELETE.
- Access/refresh token được giữ trong HttpOnly cookies; browser JavaScript không nhận token. Cookie dùng `SameSite=Lax`, bật `Secure` trong production.
- Khi request protected nhận `401`, BFF dùng refresh token để rotate và thử lại request một lần; các endpoint login/refresh/logout không đi qua nhánh retry này.
- `GET /api/session` báo browser có session cookie hay không. `DELETE /api/session` thử revoke refresh token rồi xóa cookie; response có `serverRevocationStatus` để phân biệt trạng thái revoke.
- `JWT_PUBLIC_KEY_BASE64` là public key để proxy xác minh session; không đưa JWT private key, service API key hoặc broker credential vào frontend.

Xem [API Integration Guide](../API_INTEGRATION_GUIDE.md) cho cách client gọi Gateway. Test mock và full-stack tách riêng bằng `npm run test:e2e` và `npm run test:e2e:full`; xem [Testing Strategy](../TESTING_STRATEGY.md) để biết cách chạy và [UI Design](./UI_DESIGN.md) cho quy ước giao diện.
