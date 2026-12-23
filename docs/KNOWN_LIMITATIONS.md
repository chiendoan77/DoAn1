# Hạn chế đã biết

Cập nhật ngày 2026-12-20 theo source, cấu hình và kết quả kiểm thử local. Đây không phải xác nhận production-ready.

- **Retry / traceId:** Bộ retry giới hạn cho lời gọi giữa các service và structured logging traceId chưa được ưu tiên đóng gói trong bản refactor này mà được xếp vào backlog cải thiện tiếp theo.
- **Đã xử lý nhưng chưa có CI xác nhận:** Truy vấn N+1 của `ProviderProfile.categories` được sửa bằng `@BatchSize(50)`. Việc thay `Instant.now()` bằng `Clock` tiêm qua bean `ClockConfiguration` đã làm ở nhánh `refactor/inject-clock` (không có PR mở nên chưa có Backend CI); cần CI xác nhận trước khi coi là hoàn tất.
- **Đồng bộ suspend Profile → Catalog:** Catalog nhận trạng thái khóa qua event, nên có độ trễ ngắn; trong khoảng đó package của provider vừa bị khóa vẫn hiển thị. Provider đã khóa trước khi có event cần được đối soát bằng `POST /api/admin/providers/reconciliation` một lần sau deploy.
- **Duyệt hồ sơ provider theo lô category:** khi Admin duyệt hồ sơ, mọi category đang `PENDING` được duyệt cùng lúc, không có quyết định hay audit riêng cho từng category. Đã chốt giữ nguyên và ghi nhận tại đây.
- **Suspend và access token:** Access JWT là stateless. Khi Admin suspend account, access token đang có hiệu lực vẫn dùng được tối đa 15 phút (TTL 900 giây); refresh bị chặn ngay. Chấp nhận có chủ đích, chưa có kiểm tra trạng thái theo từng request hay danh sách thu hồi token.
- **Review công khai:** Endpoint đọc review theo provider chỉ trả nội dung đánh giá và vai trò; không trả `reviewerAccountId` hay `bookingId`. Đường quản trị và `mine` vẫn trả đầy đủ.
- **API key service-to-service:** API key tĩnh, xoay thủ công và không đại diện danh tính riêng của từng service. Khi lộ key, các luồng dùng key đó có thể bị ảnh hưởng; chưa triển khai service JWT hoặc mTLS. Xem [hướng dẫn bảo mật](./SECURITY.md).
- **MySQL:** Một MySQL server chứa các schema riêng theo service; DB user của mỗi domain chỉ có quyền trên schema sở hữu. Đây vẫn là một failure domain vật lý. `backup-service` là ngoại lệ vận hành cần đọc nhiều schema để sao lưu.
- **Payment:** Payment lifecycle, webhook, refund, idempotency và saga đang deferred; không có payment service/schema.
- **Booking:** Kiểm tra chồng lịch và hạn mức đã triển khai theo DEC-007. Timezone booking cố định `Asia/Ho_Chi_Minh` (đã chốt); ranh giới slot, DST và complaint workflow vẫn cần quyết định.
- **Full-stack E2E:** Có một luồng đăng ký, xác minh email, đăng nhập và đặt lịch với backend thật; workflow chạy riêng qua `workflow_dispatch`, không chặn mọi PR.
- **Coverage:** Các surefire report hiện có trên máy (sau các thay đổi ngày 2026-12-19) ghi nhận 169 tests pass (0 failure/error/skip) trên 9 module backend. Lần đo JaCoCo gần nhất được ghi nhận ngày 2026-12-16 là 59.7% (2,466/4,130 dòng) với gate tối thiểu 10% cho từng module có test; chưa đo lại JaCoCo sau các thay đổi mới nhất.
- **Frontend dependencies:** `npm ci` ngày 2026-12-16 báo 8 advisory (7 moderate, 1 critical); chưa triage khả năng ảnh hưởng hoặc áp dụng remediation.
- **OpenAPI:** Chỉ bật trong profile `dev`; runtime 200/404 mới được kiểm chứng với Catalog, chưa xác minh runtime cho mọi service.
- **Backup:** Diễn tập restore chỉ chạy khi Admin bấm nút; nhật ký mất khi service restart và không có cảnh báo ngoài hệ thống. So sánh giới hạn 200.000 dòng/bảng, 50 dòng nội dung/bảng, 100 bảng và 60 giây. Cột nhạy cảm được che theo tên và cần rà lại khi thêm bảng/cột mới.

Trạng thái kiểm kê chi tiết nằm trong [Development Status](./DEVELOPMENT_STATUS.md); quyết định và giới hạn nghiệp vụ nằm trong [DECISIONS](./DECISIONS.md).
