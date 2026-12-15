## Mô tả

<!-- Nêu mục đích và các thay đổi chính. -->

## Loại thay đổi

- [ ] `feat` — chức năng
- [ ] `fix` — sửa lỗi
- [ ] `refactor` — tái cấu trúc
- [ ] `docs` — tài liệu
- [ ] `test` — kiểm thử
- [ ] `ci` / `chore` — công cụ hoặc cấu hình

## Kiểm tra

- [ ] Backend: `cd back-end && mvn -q test` (nếu có thay đổi backend)
- [ ] Frontend: `cd front-end && npm ci && npm run lint && npm run typecheck && npm test && npm run build` (nếu có thay đổi frontend)
- [ ] Compose: `docker compose config -q` (nếu có thay đổi Compose/environment)
- [ ] Full-stack E2E: `npm run test:e2e:full` (nếu thay đổi luồng end-to-end cần backend thật)
- [ ] Cập nhật tài liệu và bằng chứng testcase liên quan

## Checklist

- [ ] Không thêm secret, `.env`, `target/`, `node_modules/` hoặc `.next/`
- [ ] Không đổi API contract, event JSON hoặc dữ liệu/migration ngoài phạm vi đã duyệt
- [ ] Backend chỉ truy cập schema do service sở hữu
- [ ] Test mới có assertion hữu ích; không bỏ qua hoặc hạ chuẩn test hiện có
