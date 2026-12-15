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
| `src/features/` | Giao diện và logic theo account, admin, auth, booking, catalog, home, notifications và provider. |
| `src/shared/` | UI, component, hook, layout và session state dùng chung. |
| `src/lib/` | API client/DTO và tiện ích ứng dụng dùng chung. |
| `e2e/` | Kịch bản Playwright dùng mock Gateway và backend thật. |
