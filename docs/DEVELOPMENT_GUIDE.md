# Hướng dẫn phát triển

## Yêu cầu công cụ

- Backend: JDK 21, Maven 3.9+ (hoặc Docker để chạy Maven image).
- Frontend: Node.js 22+ và npm.
- Full local stack: Docker Desktop.
- Tạo khóa RS256 và local environment theo [SECURITY.md](./SECURITY.md).

## Lệnh Makefile

Từ repository root, GNU Make cung cấp các lệnh thường dùng:

| Lệnh | Tác dụng |
|---|---|
| `make up`, `make down`, `make logs` | Build/start stack, dừng stack hoặc theo dõi log. |
| `make test-backend` | Chạy `mvn test` trong `back-end/`. |
| `make test-frontend` | Chạy `npm ci`, lint, typecheck, Vitest và production build trong `front-end/`. |
| `make lint` | Chạy frontend lint. |
| `make keys` | Chạy `scripts/generate-jwt-keys.sh`; in key Base64 ra stdout, không tự ghi vào `.env`. |

`make keys` cần `sh` và OpenSSL; dùng Linux/macOS, WSL hoặc Git Bash. PowerShell có hướng dẫn tạo key riêng trong [SECURITY.md](./SECURITY.md). Trên Windows không có GNU Make, chạy các lệnh Maven/npm bên dưới trực tiếp.

## Backend

Từ repository root với Maven đã cài:

```powershell
mvn -f back-end/pom.xml -q test
mvn -f back-end/pom.xml -DskipTests package
```

Chạy một service riêng:

```powershell
mvn -f back-end/pom.xml -pl identity-service spring-boot:run
```

Không có Maven cục bộ thì dùng Maven 3.9.9/JDK 21 Docker image và mount `back-end` vào container. Một ví dụ hiện hành nằm trong [trạng thái kiểm thử](./DEVELOPMENT_STATUS.md). Test reports ở `back-end/<module>/target/surefire-reports/`.

## Frontend

Từ `front-end/`:

```powershell
npm ci
npm run dev
npm run lint
npm run typecheck
npm test
npm run build
npm run test:e2e
```

Ứng dụng frontend-only cần `API_GATEWAY_URL` trỏ tới Gateway và `JWT_PUBLIC_KEY_BASE64` để xác minh session cho protected pages; biến mẫu nằm trong `front-end/.env.example`. Trong Compose, BFF dùng `http://api-gateway:8080`; browser không gọi service port trực tiếp. `npm run test:e2e` dùng mock; `npm run test:e2e:full` cần Docker Compose và cấu hình Bootstrap Admin/Mailpit theo [Testing Strategy](./TESTING_STRATEGY.md).

## Full stack và API

Xác minh Compose bằng `docker compose config -q`; khởi động/xem log/dừng stack theo [Hướng dẫn triển khai](./DEPLOYMENT_GUIDE.md). Public API base URL local là `http://localhost:8080`. Tích hợp ngoài cần theo [API Integration Guide](./API_INTEGRATION_GUIDE.md); route summary và OpenAPI nằm trong [API_DOCUMENTATION.md](./API_DOCUMENTATION.md).

## Quy trình thay đổi

1. Đọc `AGENTS.md`, yêu cầu, architecture/decision và docs của service bị ảnh hưởng.
2. Xác định requirement ID, owner của business rule/data, API/DB/frontend dependencies và acceptance tests.
3. Nếu yêu cầu/kiến trúc đang mở, làm rõ và cập nhật trạng thái trước khi implement.
4. Thay đổi đúng owner/service; dùng DTO cho API, validate input, không chia sẻ DB/entity.
5. Thêm test cho business logic mới và cập nhật API/database/service documentation.
6. Chạy test/lint/build phù hợp; ghi trạng thái và bằng chứng trong [DEVELOPMENT_STATUS.md](./DEVELOPMENT_STATUS.md) và [TEST_CASES.csv](./TEST_CASES.csv).
7. Không đánh dấu PASS nếu thiếu test report hoặc runtime evidence tương ứng.

Không thêm service theo role/UI, không public internal ports, không đưa secret vào code hoặc browser. Payment lifecycle/saga hiện được hoãn; các policy booking chưa triển khai xem [open questions](./requirements/open-questions.md).
