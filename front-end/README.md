# Frontend

Ứng dụng Next.js App Router, React và TypeScript.

## Chạy ứng dụng

### Toàn bộ stack bằng Docker Compose

Từ thư mục gốc repository, tạo/cấu hình `.env` từ `.env.example`, sau đó chạy:

```powershell
docker compose up --build
```

Mở `http://localhost:3000`.

### Chỉ chạy frontend

Cần Node.js 22+ và npm. Từ thư mục này, cài dependencies rồi khởi động Next.js:

```powershell
npm ci
$env:API_GATEWAY_URL = "http://localhost:8080"
$env:JWT_PUBLIC_KEY_BASE64 = "<giá trị public key từ .env gốc>"
npm run dev
```

JWT public key dùng để xác minh session cho trang cần đăng nhập; không dùng signing/private key. Tên biến môi trường local được liệt kê trong `.env.example`.

Chạy các kiểm tra frontend bằng `npm run lint`, `npm run typecheck`, `npm test` và `npm run build`. Playwright: `npm run test:e2e` (mock Gateway), `npm run test:e2e:full` (backend Compose stack).

## Cấu trúc thư mục

Tìm trang theo URL trong `src/app/`, sau đó mở View được import trong `page.tsx`. Ví dụ, `/admin/backups` đi từ [trang Next.js](src/app/admin/backups/page.tsx) đến [màn hình sao lưu](src/features/admin/view/backups/backups-page.tsx).

```text
front-end/
├── public/                    Ảnh và tệp tĩnh phục vụ trực tiếp
├── src/
│   ├── app/
│   │   ├── (public)/             Trang chủ, services/[category], providers/[id]
│   │   ├── (auth)/               login, register, forgot-password, reset-password
│   │   ├── (personal)/           account, history, notifications
│   │   ├── admin/                Các trang /admin/* và layout quản trị
│   │   ├── provider-dashboard/   Hồ sơ và gói dịch vụ của nhà cung cấp
│   │   ├── api/                  Route Handler cho backend, session, health
│   │   ├── _styles/              CSS toàn ứng dụng và phông chữ cục bộ
│   │   ├── globals.css           Biến giao diện và điểm nhập CSS
│   │   └── layout.tsx            Layout gốc, phiên đăng nhập và thông báo
│   ├── features/              Màn hình và nghiệp vụ theo tính năng
│   ├── shared/                Giao diện, dữ liệu và tiện ích dùng chung
│   ├── lib/
│   │   ├── client/               HTTP client gọi /api/backend
│   │   └── server/               Xác minh phiên, làm mới token, IP và danh mục
│   └── proxy.ts               Kiểm tra phiên và chuyển hướng theo vai trò
└── e2e/                       Kịch bản Playwright
```

Theo [quy ước App Router của Next.js](https://nextjs.org/docs/app/getting-started/project-structure), tên nhóm trong ngoặc tròn được bỏ qua khi tạo URL. Ví dụ, `app/(auth)/login/page.tsx` phục vụ `/login`. Thư mục bắt đầu bằng `_` nằm ngoài hệ thống định tuyến. Các nhóm dùng chung một layout gốc. Việc kiểm tra quyền truy cập trang vẫn do [Proxy](src/proxy.ts) xử lý.

### Chọn nơi đặt mã

| Khi cần sửa | Thư mục hoặc tệp |
|---|---|
| Trang, tham số URL, dữ liệu ban đầu | `app/**/page.tsx`. Đặt CSS Module chỉ dùng cho trang cạnh tệp này. |
| Màn hình theo nghiệp vụ | `features/<tính năng>/view/`. Nếu có nhiều màn hình, nhóm theo chức năng như [quản lý nhà cung cấp](src/features/admin/view/providers/) và [quản lý lịch hẹn](src/features/admin/view/bookings/). |
| Header, footer, điều hướng | [shared/layout/](src/shared/layout/). Menu tài khoản nằm trong [site-header.tsx](src/shared/layout/site-header.tsx). |
| Nút, ô nhập, hộp thoại | [shared/ui/](src/shared/ui/) chứa điều khiển cơ bản. [shared/components/](src/shared/components/) chứa thành phần gắn với nghiệp vụ như thẻ nhà cung cấp. |
| Phiên đăng nhập và trang đích sau đăng nhập | [shared/state/session.tsx](src/shared/state/session.tsx) và [shared/utils/dashboard-links.ts](src/shared/utils/dashboard-links.ts). |
| Gọi API hoặc xử lý yêu cầu trên máy chủ | [lib/client/api.ts](src/lib/client/api.ts) gửi yêu cầu đến [app/api/](src/app/api/). Mã chỉ dùng trên máy chủ nằm ở [lib/server/](src/lib/server/). |

Dùng `@/` để tham chiếu từ `src/` và `./` cho tệp cùng thư mục. Các thư mục `features/` và `shared/` tuân theo quy ước MVVM của dự án.

## MVVM theo tính năng

Mỗi route trong `app/` chọn View và truyền dữ liệu ban đầu. Ví dụ với trang dịch vụ, khi người dùng chọn bộ lọc và bấm **Tìm kiếm**, dữ liệu đi qua các lớp sau.

| Lớp | Trách nhiệm | Ví dụ trong `src/features/catalog/` |
|---|---|---|
| View | Hiển thị JSX, CSS, chuyển sự kiện tới hook và quản lý tiêu điểm trong hộp thoại. | [service-catalog-page.tsx](src/features/catalog/view/services/service-catalog-page.tsx) |
| ViewModel | Hook React giữ bộ lọc, phân trang, trạng thái tải và lỗi. Hook nhận kết quả từ Model rồi chuẩn bị danh sách để hiển thị. | [use-service-catalog.ts](src/features/catalog/view-model/use-service-catalog.ts), [use-service-providers.ts](src/features/catalog/view-model/use-service-providers.ts) |
| Model | Hàm TypeScript tạo query hoặc payload, kiểm tra dữ liệu và gọi BFF qua `apiRequest`. | [service-providers.ts](src/features/catalog/model/service-providers.ts) |

Đặt logic dùng chung trong `shared/model/` và `shared/view-model/`. Ví dụ, trang chủ chỉ cần View vì có thể dùng trực tiếp [useCategories](src/shared/view-model/use-categories.ts) cùng [Model danh mục](src/shared/model/categories.ts). `SessionProvider` cấp trạng thái phiên cho toàn ứng dụng. HTTP client nằm trong `src/lib/client/api.ts`. Đặt DTO của từng tính năng trong thư mục `model/` tương ứng và DTO dùng chung trong `src/shared/model/`.

Đặt test cạnh lớp được kiểm tra. Dùng Vitest cho Model, `renderHook` cho ViewModel và Testing Library cho View. Chạy `npm run test:e2e -- --headed --workers=1` để xem Chromium thực hiện các luồng qua Gateway giả lập.

## Giao diện NhàTốt

- [globals.css](src/app/globals.css) khai báo biến màu và nhập phông chữ Be Vietnam Pro từ [fonts](src/app/_styles/fonts/). [interface.css](src/app/_styles/interface.css) dùng `prefers-color-scheme` để áp dụng màu tối. [controls.css](src/app/_styles/controls.css) quản lý điều khiển chung.
- Các ảnh WebP nằm trong [public/art](public/art/). [ServiceArt](src/shared/components/service-art.tsx) ghép mã danh mục với ảnh. Danh mục chưa có ảnh riêng dùng hình ngôi nhà. Ảnh nhà cung cấp thiếu hoặc lỗi dùng hình nhân viên minh họa.
- [BookingClock](src/features/catalog/view/booking/booking-clock.tsx) cho phép chỉnh giờ, phút và AM/PM sau khi chọn thời gian hẹn. Trường `datetime-local` tiếp tục nhận thao tác bàn phím, lưu giá trị và kiểm tra giới hạn thời gian.
