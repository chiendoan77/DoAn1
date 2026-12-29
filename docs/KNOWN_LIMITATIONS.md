# Hạn chế đã biết

## Kết quả ngày 29/12/2026

[WEB-06 đã được khắc phục](./WEB_VERIFICATION_2026-12-29.html#diagnosis). Khi người dùng gõ đúng lúc danh mục tải xong, biểu mẫu có thể ghi đè mã vừa chọn bằng chuỗi rỗng. Sau sửa, cả 24 lần thử trong tình huống này đều gửi đúng mã đang hiển thị và nhận HTTP 201.

[Cả bốn ca web từng lỗi đều đạt khi chạy lại](./WEB_VERIFICATION_2026-12-29.html#retest). Đã kiểm tra lưu trữ gói, thông báo duyệt gói, hiển thị lỗi đặt lịch và quyền sửa đánh giá.

Các thông báo gói lưu theo mã hồ sơ trước bản sửa chưa được chuyển về tài khoản. Sự kiện cũ gửi nhà cung cấp mà thiếu mã tài khoản cần được đối soát trước khi phát lại. Xem [Notification](./services/notification/README.md#quy-tắc-nghiệp-vụ-riêng).

Khi sửa hồ sơ, Chromium còn báo thuộc tính `pattern` của số điện thoại trong `provider-profile-form.tsx` không hợp lệ. Chưa thử gửi số sai. Qua đọc mã, `BookingCancelledConsumer` hiện ghi người hủy là “Nhà cung cấp” cả khi vai trò hủy là ADMIN. Chưa kiểm chứng nhánh Admin hủy trên web.

## Các giới hạn khác

- **Retry / traceId:** Bộ retry giới hạn cho lời gọi giữa các service và structured logging traceId chưa được ưu tiên đóng gói trong bản refactor này mà được xếp vào backlog cải thiện tiếp theo.
- **Đã xử lý và đã có CI xác nhận:** Truy vấn N+1 của `ProviderProfile.categories` được sửa bằng `@BatchSize(50)`. Việc thay `Instant.now()` bằng `Clock` tiêm qua bean `ClockConfiguration` đã pass Backend CI trên PR [#38](https://github.com/chiendoan77/DoAn1/pull/38) và đã merge vào `main` (`a8517f0`).
- **Đồng bộ suspend Profile → Catalog:** Catalog nhận trạng thái khóa qua event, nên có độ trễ ngắn; trong khoảng đó package của provider vừa bị khóa vẫn hiển thị. Provider đã khóa trước khi có event cần được đối soát bằng `POST /api/admin/providers/reconciliation` một lần sau deploy.
- **Duyệt hồ sơ provider theo lô category:** khi Admin duyệt hồ sơ, mọi category đang `PENDING` được duyệt cùng lúc, không có quyết định hay audit riêng cho từng category. Đã chốt giữ nguyên và ghi nhận tại đây.
- **Suspend và access token:** Access JWT là stateless. Khi Admin suspend account, access token đang có hiệu lực vẫn dùng được tối đa 15 phút (TTL 900 giây); refresh bị chặn ngay. Chấp nhận có chủ đích, chưa có kiểm tra trạng thái theo từng request hay danh sách thu hồi token.
- **Đọc đánh giá** `GET /api/reviews/target/{targetId}` công khai các bài đang hiển thị với mã bài, vai trò hai bên, điểm, nhận xét và thời điểm. Không trả `reviewerAccountId` hoặc `bookingId`.
- **API key service-to-service:** API key tĩnh, xoay thủ công và không đại diện danh tính riêng của từng service. Khi lộ key, các luồng dùng key đó có thể bị ảnh hưởng; chưa triển khai service JWT hoặc mTLS. Xem [hướng dẫn bảo mật](./SECURITY.md).
- **MySQL:** Một MySQL server chứa các schema riêng theo service; DB user của mỗi domain chỉ có quyền trên schema sở hữu. Đây vẫn là một failure domain vật lý. `backup-service` là ngoại lệ vận hành cần đọc nhiều schema để sao lưu.
- **Payment:** Payment lifecycle, webhook, refund, idempotency và saga đang deferred; không có payment service/schema.
- **Booking** Web hiện dùng `Asia/Ho_Chi_Minh`. Backend nhận thời điểm có độ lệch UTC. Chính sách múi giờ, biên khung giờ và xử lý khiếu nại vẫn cần quyết định theo DEC-007.
- **Full-stack E2E:** Có một luồng đăng ký, xác minh email, đăng nhập và đặt lịch với backend thật; workflow chạy riêng qua `workflow_dispatch`, không chặn mọi PR.
- **Coverage:** Các báo cáo Surefire ngày 2026-12-20 ghi nhận 169 tests pass (0 failure/error/skip) trên 9 module backend. Lần đo JaCoCo ngày 2026-12-16 là 59.7% (2,466/4,130 dòng) với gate tối thiểu 10% cho từng module có test; xem các lượt kiểm tra sau đó trong [trạng thái phát triển](./DEVELOPMENT_STATUS.md).
- **Frontend dependencies:** `npm ci` ngày 2026-12-16 báo 8 advisory (7 moderate, 1 critical); chưa triage khả năng ảnh hưởng hoặc áp dụng remediation.
- **OpenAPI:** Chỉ bật trong profile `dev`; runtime 200/404 mới được kiểm chứng với Catalog, chưa xác minh runtime cho mọi service.
- **Backup** Nhật ký API trong bộ nhớ mất khi khởi động lại. Lịch sử diễn tập và báo cáo xác minh lưu riêng. Đã thử cảnh báo với nơi nhận mô phỏng, chưa xác minh nơi nhận thật. Compare giới hạn 200.000 dòng mỗi bảng, 50 dòng xem trước mỗi bảng, 100 bảng và 60 giây. Xem [hướng dẫn vận hành](./BACKUP_RECOVERY.md).

Trạng thái kiểm kê chi tiết nằm trong [Development Status](./DEVELOPMENT_STATUS.md); quyết định và giới hạn nghiệp vụ nằm trong [DECISIONS](./DECISIONS.md).
