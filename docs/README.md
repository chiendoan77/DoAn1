# Tài liệu dự án

Tài liệu ghi nhận yêu cầu đã xác nhận, quyết định kiến trúc và implementation status. Những chi tiết chưa được xác nhận được đánh dấu **Đề xuất** hoặc **Cần xác nhận**; xem `DEVELOPMENT_STATUS.md` và service docs để phân biệt yêu cầu với chức năng đã kiểm thử.

## Tài liệu chính

- [README gốc](../README.md): giới thiệu, kiến trúc, ảnh giao diện và quick start.
- [requirements/README.md](./requirements/README.md): yêu cầu tổng hợp, phạm vi đã xác nhận và trạng thái triển khai.
- [ARCHITECTURE.md](./ARCHITECTURE.md): kiến trúc và trạng thái triển khai hiện tại.
- [database/database-overview.md](./database/database-overview.md): server/schema inventory và giới hạn migration.
- [API_DOCUMENTATION.md](./API_DOCUMENTATION.md): route summary, OpenAPI và quy ước contract hiện hành.
- [API_INTEGRATION_GUIDE.md](./API_INTEGRATION_GUIDE.md): cách client bên ngoài kết nối Gateway, xác thực và gọi API qua ví dụ.
- [SECURITY.md](./SECURITY.md): baseline bảo mật đề xuất.
- [Security Policy](../SECURITY.md): cách báo cáo lỗ hổng và nhánh/phiên bản được hỗ trợ.
- [DEVELOPMENT_GUIDE.md](./DEVELOPMENT_GUIDE.md): quy trình phát triển.
- [TESTING_STRATEGY.md](./TESTING_STRATEGY.md): chiến lược kiểm thử.
- [Đối chiếu 53 ca còn lại ngày 30/12/2026](./VERIFICATION_53_2026-12-30.html) gồm 45 ca theo tiêu chí ban đầu, 5 ca theo tiêu chí cập nhật và 3 ca Pact, R2 vừa hoàn tất. Sổ đạt 213/213. Xem [quy trình Pact](./TESTING_STRATEGY.md#pact-giữa-booking-và-catalog) và [phạm vi kiểm thử R2](./BACKUP_HANDOVER.md).
- Kiểm tra lại ngày 30/12/2026 gồm [quyền tệp, Full Restore và Compare](./BACKUP_HANDOVER.md#kiểm-tra-lại-ngày-30122026) cùng [định dạng điện thoại nhà cung cấp](./WEB_VERIFICATION_2026-12-29.html#phone-retest).
- [Kiểm chứng web ngày 29/12/2026](./WEB_VERIFICATION_2026-12-29.html) gồm 22 ca web và 4 ca Gateway đều đạt sau sửa, kèm [36 lần thử riêng WEB-06](./WEB_VERIFICATION_2026-12-29.html#diagnosis), ảnh, phản hồi HTTP và kết quả các lượt trước. Mở tệp HTML bằng trình duyệt để xem ngoại tuyến.
- [TEST_CASES.csv](./TEST_CASES.csv): danh sách testcase và trạng thái thực thi gần nhất; mỗi trạng thái có đường dẫn bằng chứng.
- [DEPLOYMENT_GUIDE.md](./DEPLOYMENT_GUIDE.md): hướng triển khai dự kiến.
- [DEVELOPMENT_STATUS.md](./DEVELOPMENT_STATUS.md): trạng thái đã kiểm kê.
- [KNOWN_LIMITATIONS.md](./KNOWN_LIMITATIONS.md): hạn chế và rủi ro còn lại theo bằng chứng hiện tại.
- [ROADMAP.md](./ROADMAP.md): các phase đề xuất.
- [DECISIONS.md](./DECISIONS.md): quyết định và đề xuất kiến trúc.
- [CHANGELOG.md](./CHANGELOG.md): lịch sử thay đổi tài liệu.

## Phân tích

- `requirements/`: yêu cầu chức năng, phi chức năng, nghiệp vụ và câu hỏi mở.
- `architecture/`: ngữ cảnh, ranh giới service, giao tiếp, xác thực, đặt lịch và triển khai.
- `database/`: overview, ownership và quan hệ dữ liệu khái niệm.
- [frontend/README.md](./frontend/README.md): phạm vi, kiến trúc, service ownership và tích hợp BFF.
- [frontend/UI_DESIGN.md](./frontend/UI_DESIGN.md): design system, patterns giao diện và trạng thái kiểm chứng.
- `services/`: README hợp nhất cho API Gateway và sáu domain services đang triển khai. Backup là service vận hành, không phải domain service.

## Quy ước trạng thái

- **Đã xác nhận**: người dùng đã chấp thuận rõ ràng.
- **Đề xuất**: phương án suy ra từ mô tả dự án, cần chấp thuận trước khi triển khai.
- **Cần xác nhận**: thiếu quyết định nghiệp vụ hoặc kỹ thuật.
- **Chưa triển khai**: feature/domain behavior chưa có implementation evidence; app skeleton hoặc smoke test không đồng nghĩa feature đã hoàn tất.

Khi tài liệu và source code khác nhau, kiểm tra trạng thái thực tế, không xóa hoặc sửa code chỉ để khớp tài liệu.
