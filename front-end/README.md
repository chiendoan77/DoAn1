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

| Đường dẫn | Nội dung |
|---|---|
| `src/app/` | Route, layout và route handler Next.js, gồm cả BFF. |
| `src/features/` | Các màn hình theo tính năng, tổ chức theo MVVM. |
| `src/shared/` | Model, ViewModel, UI, hook, layout và trạng thái phiên dùng chung. |
| `src/lib/` | API client/DTO và tiện ích ứng dụng dùng chung. |
| `e2e/` | Kịch bản Playwright dùng mock Gateway và backend thật. |

## MVVM theo tính năng

Mỗi route trong `app/` chọn View và truyền dữ liệu ban đầu. Ví dụ với trang dịch vụ, khi người dùng chọn bộ lọc và bấm **Tìm kiếm**, dữ liệu đi qua các lớp sau.

| Lớp | Trách nhiệm | Ví dụ trong `src/features/catalog/` |
|---|---|---|
| View | Hiển thị JSX, CSS, chuyển sự kiện tới hook và quản lý tiêu điểm trong hộp thoại. | [service-catalog-page.tsx](src/features/catalog/view/service-catalog-page.tsx) |
| ViewModel | Hook React giữ bộ lọc, phân trang, trạng thái tải và lỗi. Hook nhận kết quả từ Model rồi chuẩn bị danh sách để hiển thị. | [use-service-catalog.ts](src/features/catalog/view-model/use-service-catalog.ts), [use-service-providers.ts](src/features/catalog/view-model/use-service-providers.ts) |
| Model | Hàm TypeScript tạo query hoặc payload, kiểm tra dữ liệu và gọi BFF qua `apiRequest`. | [service-providers.ts](src/features/catalog/model/service-providers.ts) |

Đặt logic dùng chung trong `shared/model/` và `shared/view-model/`. Ví dụ, trang chủ chỉ cần View vì có thể dùng trực tiếp [useCategories](src/shared/view-model/use-categories.ts) cùng [Model danh mục](src/shared/model/categories.ts). `SessionProvider` cấp trạng thái phiên cho toàn ứng dụng. HTTP client nằm trong `src/lib/api.ts`. Đặt DTO của từng tính năng trong thư mục `model/` tương ứng và DTO dùng chung trong `src/shared/model/`.

Đặt test cạnh lớp được kiểm tra. Dùng Vitest cho Model, `renderHook` cho ViewModel và Testing Library cho View. Chạy `npm run test:e2e -- --headed --workers=1` để xem Chromium thực hiện các luồng qua Gateway giả lập.


## Giao diện NhàTốt

- [globals.css](src/app/globals.css) khai báo biến màu và nhập phông chữ Be Vietnam Pro từ [fonts](src/app/fonts/). [interface.css](src/app/interface.css) dùng `prefers-color-scheme` để áp dụng màu tối. [controls.css](src/app/controls.css) quản lý điều khiển chung.
- Các ảnh WebP nằm trong [public/art](public/art/). [ServiceArt](src/shared/components/service-art.tsx) ghép mã danh mục với ảnh. Danh mục chưa có ảnh riêng dùng hình ngôi nhà. Ảnh nhà cung cấp thiếu hoặc lỗi dùng hình nhân viên minh họa.
- [BookingClock](src/features/catalog/view/booking-clock.tsx) cho phép chỉnh giờ, phút và AM/PM sau khi chọn thời gian hẹn. Trường `datetime-local` tiếp tục nhận thao tác bàn phím, lưu giá trị và kiểm tra giới hạn thời gian.
