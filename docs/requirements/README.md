# Yêu cầu và phạm vi

Đây là nguồn tổng hợp yêu cầu đã xác nhận, đề xuất và các ranh giới domain. Việc một yêu cầu đã được chấp thuận không đồng nghĩa implementation đã hoàn tất; trạng thái code/test được ghi riêng trong [DEVELOPMENT_STATUS](../DEVELOPMENT_STATUS.md). Quyết định kiến trúc có lịch sử tại [DECISIONS](../DECISIONS.md).

## Mục tiêu và ranh giới

Nền tảng hỗ trợ khách tìm dịch vụ dọn dẹp/sửa chữa theo package, provider quản lý hồ sơ/package và booking, Admin thực hiện kiểm duyệt theo domain owner. Admin là role/portal, không phải service.

| Thành phần | Sở hữu / trách nhiệm |
|---|---|
| Identity | Tài khoản, credential, role và account status. |
| Profile | Customer/provider profiles, approval/suspension và rating projection. |
| Catalog | Category, package, giá và moderation. |
| Booking | Booking, status, package/participant snapshots và eligibility cho Review. |
| Review | Nội dung review, edit/moderation và `ReviewSubmitted` outbox. |
| Notification | In-app inbox và tùy chọn SMTP cho event đã hỗ trợ. |
| API Gateway | Edge routing/JWT verification, không chứa domain state. |
| Backup | Thành phần vận hành cho backup/recovery, không phải domain service. |
| Payment | Đã loại khỏi backend; lifecycle/provider integrations deferred. Xem [Kế hoạch Payment](../ROADMAP.md). |
| Marketplace | Tên nhóm màn hình frontend; không phải service hoặc API owner. |

Service chỉ ghi vào dữ liệu mình sở hữu. Giao tiếp giữa services dùng API/DTO hoặc event; không join/truy vấn trực tiếp schema của nhau. Chi tiết ownership ở [database](../database/data-ownership.md), luồng ở [architecture](../ARCHITECTURE.md).

## Yêu cầu chức năng

| ID | Yêu cầu | Trạng thái chấp thuận | Implementation hiện tại |
|---|---|---|---|
| ID-FR-001 | Đăng ký với email, phone, username, họ tên và mật khẩu; đăng nhập bằng email hoặc phone. | Đã xác nhận. | Identity có email verification, RS256 và refresh-token rotation. |
| ID-FR-002 | Phân biệt CUSTOMER, PROVIDER và ADMIN; đăng ký công khai không tự cấp ADMIN. | Đã xác nhận. | Đã triển khai trong Identity. |
| ID-FR-003 | Backend kiểm tra role và ownership cho thao tác nhạy cảm. | Ràng buộc bảo mật đã xác nhận. | Authorization nằm trong service sở hữu workflow. |
| ID-FR-004 | Access token dùng RS256; refresh token có rotation/revoke. | Đã xác nhận. | Đã triển khai; access JWT còn hiệu lực đến TTL sau logout. |
| PROFILE-FR-001 | Customer quản lý tên hiển thị, điện thoại và địa chỉ mặc định. | Đã xác nhận. | Profile CRUD và avatar upload đã có. |
| MARKET-FR-001 | Khách duyệt/tìm dịch vụ, xem giá và provider. | Đã xác nhận; Marketplace là nhóm UI, không phải service. | Catalog browse và Profile search/lookup đã có. |
| MARKET-FR-002 | Provider khai báo hồ sơ và package có giá. | Đã xác nhận. | Profile/Catalog workflow; package được booking snapshot. |
| MARKET-FR-003 | Admin quản lý/duyệt provider và catalog theo owner. | Đã xác nhận. | Profile/Catalog Admin APIs; không có `admin-service`. |
| CAT-FR-001 | Category động; public chỉ thấy category active; category inactive không dùng cho package/booking mới. | Đã xác nhận. | Catalog CRUD/history và active filtering đã có. |
| PROFILE-FR-002 | Provider đăng ký category bổ sung; từng category có duyệt riêng và rejection reason. | Đã xác nhận. | Profile category queue/decision/outbox đã có; pending request có thể rút. |
| BOOK-FR-001 | Customer tạo booking từ package đã duyệt, có thời gian, địa chỉ và mô tả; lưu snapshot package. | Đã xác nhận. | Booking xác minh Catalog/Profile và lưu tên/giá/thời lượng. |
| BOOK-FR-002 | Provider chỉ xung đột với booking có slot overlap; state transition do backend quản lý. | Đã xác nhận; timezone/boundary policy còn mở. | Overlap dùng interval `[scheduledAt, endAt)`; status ownership được kiểm tra. |
| BOOK-FR-003 | Tối đa hai booking mở/category/customer; booking thứ hai chờ Admin, lần ba bị chặn. | Đã xác nhận theo DEC-007. | `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED` tính quota; row locks serialize request. |
| BOOK-FR-004 | Customer/provider xem booking thuộc quyền; Admin tra cứu và quyết định booking đang chờ. | Đã xác nhận. | History, Admin query/review và cancellation đã có. |
| FEEDBACK-FR-001 | Hai participant review nhau sau booking hoàn tất, tối đa một review/account/booking. | Đã xác nhận; deletion/dispute policy còn mở. | Review kiểm tra Booking eligibility; edit và Admin moderation đã có. |
| NOTIFY-FR-001 | Thông báo các sự kiện nghiệp vụ đã chọn. | Đã xác nhận theo từng event/channel. | In-app cho package/provider decisions và Booking completion/cancellation; SMTP opt-in. |
| PAY-FR-001 | Ý tưởng multi-provider adapter được ghi nhận; cần xác định lifecycle/callback trước khi public API. | Chỉ là định hướng kiến trúc; Payment bị hoãn và service đã bị xóa. | Không có Payment service, schema, API hay saga. |
| SUPPORT-FR-001 | Customer gửi và theo dõi complaint. | Chưa xác nhận phạm vi MVP. | Chưa triển khai complaint workflow. |

Route, quyền và contract được tổng hợp ở [API_DOCUMENTATION](../API_DOCUMENTATION.md); service owner docs nằm trong [`services/`](../services).

## Yêu cầu phi chức năng

Các mục đánh dấu **Đề xuất** chưa phải SLA và không tạo ngưỡng số liệu nếu chưa có quyết định.

| ID | Yêu cầu / ràng buộc | Trạng thái |
|---|---|---|
| NFR-001 | Hệ thống phù hợp quy mô đồ án, dễ chạy local, kiểm thử và bảo trì. | Định hướng; chưa có metric. |
| NFR-002 | Browser dùng BFF/Gateway; không truy cập database hoặc internal service ports. | Ràng buộc kiến trúc đã áp dụng. |
| NFR-003 | Mọi API nhạy cảm kiểm tra xác thực, role và resource ownership trong service owner. | Ràng buộc đã xác nhận; cần duy trì test. |
| NFR-004 | Password dùng password-hashing phù hợp; secrets không commit hoặc gửi xuống browser. | Yêu cầu bảo mật. |
| NFR-005 | Input được validate; lỗi không làm lộ credential, key hoặc stack trace. | Baseline; kiểm tra theo API/test. |
| NFR-006 | Booking có test state transition, ownership, quota/slot và lỗi chính. | Baseline; evidence trong [TEST_CASES](../TEST_CASES.csv). |
| NFR-007 | Giao diện hỗ trợ desktop, tablet và mobile. | Đề xuất; breakpoint/UX threshold cần chốt. |
| NFR-008 | Cấu hình tách khỏi source, local setup có thể lặp lại. | Ràng buộc đã áp dụng qua `.env.example`/Compose. |
| NFR-009 | Chỉ thêm hạ tầng/dependency khi có use case cụ thể và lợi ích được duyệt. | Ràng buộc kiến trúc; không thêm theo role/UI. |

## Business rules đã xác nhận và giới hạn

- Booking kiểm tra slot overlap theo `[scheduledAt, endAt)`; timezone và boundary semantics còn mở.
- Một customer có tối đa hai booking mở cùng category. Booking thứ hai giữ quota/slot ở `PENDING_ADMIN_REVIEW`; Admin approve/reject hoặc customer hủy; booking thứ ba bị chặn.
- Giá package là VND nguyên số và được snapshot vào booking; tax, quote, payment amount và refunds chưa chốt.
- Review chỉ sau booking COMPLETED và Booking xác nhận participant; Profile sở hữu rating projection.
- Không có transaction xuyên service/database; outbox dùng cho event delivery đã triển khai.
- Không diễn giải **Đề xuất**, **Cần xác nhận** hoặc **Chưa triển khai** thành quyền thực thi.

## Câu hỏi còn mở

Danh sách quyết định còn thiếu, trạng thái và ghi chú đã cập nhật nằm trong [open-questions.md](./open-questions.md).
