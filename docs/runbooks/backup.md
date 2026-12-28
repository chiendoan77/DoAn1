# Xử lý cảnh báo sao lưu

Khi nhận cảnh báo, kiểm tra worker có phản hồi không, giao dịch nào còn chờ lưu, tác vụ có tiến triển không và lần diễn tập nào đã xác minh được dữ liệu. Đọc **Status → Targets** và **Alerts** trong Prometheus, sau đó mở **Admin → Sao lưu → Tổng quan** nếu đường quản trị còn hoạt động. Các truy vấn dưới đây dùng số liệu của job `backup-service`.

Ghi thời gian UTC, tên cảnh báo, tác vụ và bước đang chạy vào hồ sơ sự cố. Nếu chưa xử lý được, chuyển cho người phụ trách vận hành MySQL và backup của dự án. Khi nghi ngờ mất dữ liệu, bảo toàn bản còn lại, dừng thao tác thay dữ liệu và dùng [quy trình recovery](../BACKUP_RECOVERY.md). Không đưa mật khẩu, nội dung bản sao hoặc khóa R2 vào hồ sơ cảnh báo.

## BackupWorkerDown

Prometheus mất kết nối hoặc không còn thấy mục tiêu trong 1 phút. Xem `up{job="backup-service"}` và lỗi scrape. Kiểm tra tiến trình, mạng nội bộ, tên dịch vụ và cấu hình Prometheus. Trước khi khởi động lại MySQL cần bảo toàn log có nguy cơ hết hạn. Sau khi kết nối lại, kiểm tra riêng lần quét thành công và Full Backup.

## BackupStateUnavailable

Endpoint trả lời nhưng không có số liệu trạng thái hợp lệ trong 1 phút. Xem `backup_state_available`, kiểm tra volume `backup-worker-state`, quyền đọc và ghi, dung lượng và `status.json`. Giữ bản lỗi để điều tra. Đối chiếu với R2 và audit trước khi khôi phục trạng thái.

## BackupScanStalled

Sau 2 phút vẫn chưa có lần quét được xác nhận kể từ lúc khởi động, lần quét đã quá hai khoảng chờ hoặc chưa đo được mốc giao dịch. Đối chiếu `backup_binlog_scan_age_seconds`, `backup_binlog_scan_confirmed`, `backup_binlog_timing_unknown` và tác vụ đang giữ khóa. Kiểm tra quyền MySQL, volume binlog và kết nối R2. Máy ít ghi có thể ở `IDLE` trong khi lần quét vẫn cập nhật bình thường.

## BackupBinlogGap

Có ít nhất một khoảng thiếu trong 30 giây. Xem `backup_binlog_missing_ranges` và danh sách `missingBinlogs` ở Admin dù lỗi archive đã trống. Giữ file cục bộ, xác minh UUID và SHA256 trước khi bổ sung từ nguồn tin cậy. Không ghép hai lịch sử hoặc chuyển log để thử.

## BackupTaskFailed

Lỗi tồn tại trong 30 giây. Xem `backup_error_active` theo `task`, kiểm tra thời gian `backup_last_error_timestamp_seconds` và đối chiếu audit theo mã tác vụ trên Admin. Kiểm tra kết nối và quyền R2, dung lượng hoặc đích recovery tùy tác vụ. Với lỗi nguồn hoặc trùng tên, giữ kho cũ chỉ đọc. Kiểm tra đúng kết quả sau khi thử lại.

## BackupJobLongRunning

Thời gian chạy vượt 7.200 giây liên tục thêm 1 phút. Xem `backup_operation_running_seconds`, `backup_scheduled_running_seconds`, bước đang chạy và tiến độ truyền dữ liệu. Mốc này dựa trên giới hạn hai giờ của một số bước MySQL. Một tác vụ nhiều bước có thể chạy lâu hơn. Không tự hủy phiên hoặc giải phóng khóa khi chưa kiểm tra đích.

## BackupFullMissingOrLate

Trong 2 phút chưa thấy tuổi bản sao hợp lệ hoặc bản sao đã quá hai lần khoảng chờ Full Backup. Xem `backup_full_age_seconds`, `backup_full_overdue` và tác vụ theo lịch. Đối chiếu metadata, tệp nén và SHA256 trên R2. Nếu vừa mất trạng thái cục bộ, xác minh kho trước khi kết luận mất bản sao.

## BackupTempSpaceLow

Trong 1 phút dung lượng tạm chưa đọc được hoặc thấp hơn kích thước Full Backup nén gần nhất. So sánh `backup_temp_free_bytes` với `backup_full_size_bytes`. Kiểm tra filesystem của thư mục `work` và dự trù thêm dung lượng giải nén, binlog, SQL phát lại. Không xóa chứng cứ hay file của tác vụ đang chạy.

## BackupDrillUnverified

Kết quả gần nhất chưa xác minh đủ dữ liệu trong 30 giây. Đọc `backup_drill_unverified`, `backup_drill_last_success_timestamp_seconds` và bước lỗi trong tab Diễn tập. Kiểm tra báo cáo snapshot, Flyway và đích thử trước khi diễn tập lại. Kết quả `PARTIAL` không thay mốc `PASS` đã xác minh.

## Xác nhận phục hồi

Đối chiếu chỉ số đã trở về bình thường và có lần kiểm tra thành công mới. Xác minh trạng thái các cảnh báo liên quan, vì một chỉ số có thể biến mất khi worker dừng. Ghi người kiểm tra, thời gian và bằng chứng trước khi đóng sự cố. Trạng thái `resolved` của nơi nhận chỉ xác nhận điều kiện cảnh báo đã hết.

Các ngưỡng trên dùng cho giám sát nội bộ. Bốn lần quét Prometheus theo cấu hình 15 giây tương ứng khoảng một phút. Chưa có RPO, người trực, kênh gửi, ngưỡng đánh thức người trực, thời gian nhắc lại hoặc quy trình xác nhận bên ngoài được phê duyệt. Khi cả máy chạy Prometheus và worker cùng mất, cần giám sát từ một máy độc lập để phát hiện sự cố.
