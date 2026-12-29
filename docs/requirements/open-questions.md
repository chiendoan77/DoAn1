# Câu hỏi cần xác nhận

Các quyết định đã chốt được ghi rõ; câu hỏi còn mở không được tự suy diễn thành behavior mới. Implementation status được đối chiếu ngày 2026-12-20; xem [yêu cầu tổng hợp](./README.md) và [development status](../DEVELOPMENT_STATUS.md).

| ID | Câu hỏi | Trạng thái / lý do |
|---|---|---|
| OQ-001 | Phạm vi MVP cần hoàn tất thêm những luồng nào? | Core hiện có: auth/role, hồ sơ, catalog/package, booking, Admin theo domain, review và in-app notification. Payment không thuộc MVP hiện tại; complaint, outbound channels và production rollout chưa được chốt. |
| OQ-002 | Modular monolith hay microservices? | **Đã trả lời:** API Gateway cùng Identity, Profile, Catalog, Booking, Review, Notification; Backup là service vận hành. Marketplace và Payment đã bị loại khỏi backend theo DEC-018/019. |
| OQ-003 | Provider là account riêng hay account có thể kiêm customer? | Implementation hiện gán một role cho account; chính sách cho phép một người có nhiều role/account hay không vẫn cần chốt. |
| OQ-004 | Khách chọn provider hay hệ thống phân công? | Web hiện cho khách chọn nhà cung cấp và gói. Booking lấy nhà cung cấp từ gói. Chính sách phân công tự động còn mở. |
| OQ-005 | Thời lượng, múi giờ và biên lịch hẹn được tính thế nào? | Web nhập và hiển thị theo `Asia/Ho_Chi_Minh`. Backend nhận `OffsetDateTime` và hiện kiểm tra `[scheduledAt, endAt)` theo thời lượng gói. Chính sách nghiệp vụ về múi giờ, DST và biên khung giờ vẫn mở theo DEC-007. |
| OQ-006 | Giá cố định, quote, phí/thuế và currency ra sao? | Package price là VND nguyên số và Booking lưu snapshot; quote, tax/fee và payment amount chưa được chốt. |
| OQ-007 | Payment provider/method/callback nào sẽ cần trong tương lai? | Không có Payment service/API trong backend. Chỉ xem xét lại khi được yêu cầu rõ; provider, method, callback/signature và lifecycle đều còn mở. |
| OQ-008 | Chính sách accept/reject, đổi/hủy booking và refund ra sao? | State transition và cancel endpoint đã có; khoảng thời gian/điều kiện hủy và reschedule policy còn mở. Refund thuộc payment plan deferred. |
| OQ-009 | Review có cho sửa/xóa hoặc Admin ẩn/kiểm duyệt không? | Owner edit và Admin hide/unhide có API hiện hành; delete, dispute process và tiêu chí moderation còn mở. |
| OQ-010 | Khiếu nại có thuộc MVP, ai xử lý và trạng thái nào cần có? | Complaint workflow chưa xác nhận/triển khai. Admin review booking thứ hai là quota workflow, không phải complaint record. |
| OQ-011 | Upload ảnh có cần trong MVP; retention/access policy thế nào? | Upload JPEG/PNG/WebP tối đa 5 MB qua Profile/R2 đã triển khai; retention, xóa và lifecycle policy cần chốt. |
| OQ-012 | Notification cần những channel và consent nào? | In-app cho event hiện có; SMTP là opt-in. Push/SMS, templates, preferences/consent và SMTP production chưa chốt. |
| OQ-013 | Admin được phép quản trị đến mức nào và cần audit gì? | JWT + ADMIN role và service API key đã chọn; cần tiếp tục chốt production key provisioning/rotation, audit retention và các thao tác được phép. |
| OQ-014 | Khu vực, tiền tệ và ngôn ngữ có giới hạn không? | Giá dùng VND; khu vực phục vụ, locale và hỗ trợ đa ngôn ngữ còn mở. |
| OQ-015 | Production deployment, backup/monitoring/security requirements là gì? | Local Compose và backup flows đã có một phần; production target, retention, capacity và operational SLO chưa chốt. |
| OQ-016 | CI nào và runtime Java nào dùng để triển khai? | GitHub Actions và Java 21 dùng cho CI; production hosting/runtime/deployment strategy còn mở. |
| OQ-017 | Complaint context nào được Admin xem khi review booking lặp? | Hold lần hai `PENDING_ADMIN_REVIEW` và Admin approve/reject đã triển khai; complaint record/context riêng vẫn chưa có. |
| OQ-018 | Quota hai booking mở tính theo category/status nào? | **Đã trả lời theo DEC-007:** quota theo customer/category; `REQUESTED`, `PENDING_ADMIN_REVIEW`, `ACCEPTED` tính quota; `REJECTED`, `CANCELLED`, `COMPLETED` giải phóng. |
| OQ-019 | Admin có thể tạo provider profile thay provider hay chỉ duyệt hồ sơ? | **Đã trả lời trong implementation:** Admin có thể tạo hồ sơ provider qua Profile API và duyệt hồ sơ hiện có. |
| OQ-020 | Review hai chiều có tiêu chí/rating projection nào; cần moderation/edit/delete không? | Booking eligibility, mỗi participant một review, Profile rating projection, owner edit và Admin moderation đã có. Xóa review, tiêu chí review customer và dispute policy còn mở. |

Không tạo skeleton hoặc public contract chỉ để lấp câu hỏi mở. Chỉ mở rộng behavior sau khi owner, quyết định nghiệp vụ và acceptance criteria được xác nhận.
