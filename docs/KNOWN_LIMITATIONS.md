# Hạn chế đã biết

Cập nhật ngày 2026-12-16 theo source, cấu hình và kiểm thử local. Đây không phải xác nhận production-ready.

- **Truy vấn N+1 & Clock / Retry:** Truy vấn N+1 tại `ProviderProfile.categories`, việc tiêm `Clock` thay thế `Instant.now()`, bộ retry giới hạn cho lời gọi giữa các service, và structured logging traceId chưa được ưu tiên đóng gói trong bản refactor này mà được xếp vào backlog cải thiện tiếp theo.
- **Suspend và access token:** Access JWT là stateless. Khi Admin suspend account, access token đang có hiệu lực vẫn dùng được tối đa 15 phút (TTL 900 giây); refresh bị chặn ngay. Chấp nhận có chủ đích, chưa có kiểm tra trạng thái theo từng request hay danh sách thu hồi token.
- **Review công khai:** Endpoint đọc review theo provider chỉ trả nội dung đánh giá và vai trò; không trả `reviewerAccountId` hay `bookingId`. Đường quản trị và `mine` vẫn trả đầy đủ.
- **API key service-to-service:** API key tĩnh, xoay thủ công và không đại diện danh tính riêng của từng service. Khi lộ key, các luồng dùng key đó có thể bị ảnh hưởng; chưa triển khai service JWT hoặc mTLS. Xem [hướng dẫn bảo mật](./SECURITY.md).
- **MySQL:** Một MySQL server chứa các schema riêng theo service; DB user của mỗi domain chỉ có quyền trên schema sở hữu. Đây vẫn là một failure domain vật lý. `backup-service` là ngoại lệ vận hành cần đọc nhiều schema để sao lưu.
- **Payment:** Payment lifecycle, webhook, refund, idempotency và saga đang deferred; không có payment service/schema.
- **Booking:** Kiểm tra chồng lịch và hạn mức đã triển khai theo DEC-007. Chính sách timezone/ranh giới slot và complaint workflow vẫn cần quyết định.
- **Full-stack E2E:** Có một luồng đăng ký, xác minh email, đăng nhập và đặt lịch với backend thật; workflow chạy riêng qua `workflow_dispatch`, không chặn mọi PR.
- **Coverage:** Lần `mvn -q verify` ngày 2026-12-16 chạy 129 tests, không failure/error/skip. JaCoCo line coverage tổng hợp là 59.7% (2,466/4,130 dòng) trên 11 module có test; gate hiện tại là tối thiểu 10% cho từng module có test.
- **Frontend dependencies:** `npm ci` ngày 2026-12-16 báo 8 advisory (7 moderate, 1 critical); chưa triage khả năng ảnh hưởng hoặc áp dụng remediation.
- **OpenAPI:** Chỉ bật trong profile `dev`; runtime 200/404 mới được kiểm chứng với Catalog, chưa xác minh runtime cho mọi service.
- **Backup:** Diễn tập restore chỉ chạy khi Admin bấm nút; nhật ký mất khi service restart và không có cảnh báo ngoài hệ thống. So sánh giới hạn 200.000 dòng/bảng, 50 dòng nội dung/bảng, 100 bảng và 60 giây. Cột nhạy cảm được che theo tên và cần rà lại khi thêm bảng/cột mới.

Trạng thái kiểm kê chi tiết nằm trong [Development Status](./DEVELOPMENT_STATUS.md); quyết định và giới hạn nghiệp vụ nằm trong [DECISIONS](./DECISIONS.md).
