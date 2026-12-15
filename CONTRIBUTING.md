# Đóng góp

## Nhánh và commit

- Dùng nhánh ngắn theo dạng `feature/<mô-tả>`, `fix/<mô-tả>` hoặc `chore/<mô-tả>`.
- Commit theo Conventional Commits: `feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `ci:` hoặc `chore:`; mỗi commit nên chứa một thay đổi độc lập.
- Mở pull request bằng template tại `.github/pull_request_template.md`; ghi rõ phạm vi, kiểm tra đã chạy và hạng mục chưa xác minh.

## Kiểm tra trước khi gửi

Từ repository root:

```sh
make test-backend
make test-frontend
docker compose config -q
```

`make test-frontend` chạy `npm ci`, lint, typecheck, Vitest và build. Khi thay đổi luồng trình duyệt dùng backend thật, xem [Testing Strategy](docs/TESTING_STRATEGY.md) để cấu hình và chạy `npm run test:e2e:full`. Lệnh test trực tiếp và yêu cầu công cụ nằm trong [Development Guide](docs/DEVELOPMENT_GUIDE.md).

## Ranh giới dự án

- Thay đổi business logic tại service sở hữu dữ liệu/workflow; không truy cập schema service khác.
- Giữ nguyên API/event contracts nếu không có yêu cầu thay đổi được duyệt; cập nhật docs và test của consumer bị ảnh hưởng.
- Không commit secret hoặc build output. Với migration, thay đổi cấu hình hoặc luồng liên service, bổ sung bằng chứng xác minh tương ứng.
