# Backup và Point-in-Time Recovery

## Kiến trúc

- MySQL 8.0 ghi ROW binary log tại `/var/lib/mysql/doan1-bin.*`.
- `backup-service` dùng tài khoản chỉ đọc để dump và archive; mọi dữ liệu dựng cho thử nghiệm chỉ vào `mysql-recovery`.
- Full Backup được nén gzip, tải lên R2 cùng SHA256 và metadata.
- `backup-service` không tự ghi dữ liệu hoặc thay cơ sở dữ liệu trên máy chủ MySQL chính.

## Cấu hình R2

Các khóa R2 restore là tùy chọn. Nếu bỏ trống, `backup-service` dùng khóa chính đã cấu hình. Nếu chỉ đặt một khóa, API từ chối cấu hình và yêu cầu đặt đủ cặp.

```env
R2_ACCOUNT_ID=
R2_ACCESS_KEY_ID=
R2_SECRET_ACCESS_KEY=
R2_RESTORE_ACCESS_KEY_ID=
R2_RESTORE_SECRET_ACCESS_KEY=
R2_BUCKET=doan1-backups
R2_ENDPOINT=
R2_REGION=auto
MYSQL_BACKUP_USERNAME=doan1_backup
MYSQL_BACKUP_PASSWORD=
RECOVERY_MYSQL_ROOT_PASSWORD=
```

Không commit `.env`. Khóa chính cần quyền ghi object cho backup; khóa restore nên là khóa read-only riêng. Truyền mật khẩu MySQL qua `MYSQL_PWD`, không đưa mật khẩu lên command line.

Tài khoản backup chỉ được cấp `SELECT` trên các schema nghiệp vụ. Script khởi tạo giữ quyền riêng và không cấp quyền ghi/DDL.

## Runbook restore thủ công: dừng hẳn rồi restore

Chỉ thực hiện khi MySQL chính có đủ bảo vệ và đã có quyết định vận hành.

1. Dừng toàn bộ container ứng dụng ghi dữ liệu:

```powershell
docker compose stop api-gateway identity-service profile-service catalog-service booking-service review-service notification-service
```

2. Xác nhận không còn writer hoặc kết nối ứng dụng:

```powershell
docker compose exec mysql mysql -uroot -e "SHOW FULL PROCESSLIST"
```

Đặt `MYSQL_PWD` trong terminal thay vì truyền mật khẩu trên command line:

```powershell
$env:MYSQL_PWD = "<MYSQL_ROOT_PASSWORD>"
docker compose exec -e MYSQL_PWD mysql mysql -uroot -N -e "SHOW FULL PROCESSLIST"
```

3. Giữ bản dump hiện tại và ghi lại SHA256 trước restore:

```powershell
docker compose exec mysql mysqldump --single-transaction --routines --triggers --events --all-databases > primary-before-restore.sql
Get-FileHash primary-before-restore.sql -Algorithm SHA256
```

4. Restore vào MySQL chính bằng đường recovery đã xác minh. Thao tác này chỉ do operator chạy sau khi file được kiểm tra; không dùng API Admin để ghi đè MySQL chính.

```powershell
$env:MYSQL_PWD = "<MYSQL_ROOT_PASSWORD>"
Get-Content recovery-verified.sql | docker compose exec -T mysql mysql -uroot
```

5. Kiểm tra số bảng, số dòng và ứng dụng sau khi restore:

```powershell
docker compose exec mysql mysql -uroot -N -e "SELECT table_schema, COUNT(*) FROM information_schema.tables WHERE table_schema LIKE 'doan1_%' GROUP BY table_schema"
docker compose exec mysql mysql -uroot -N -e "SHOW VARIABLES LIKE 'log_bin'"
```

6. Chỉ bật ứng dụng lại sau khi kiểm tra PASS:

```powershell
docker compose start api-gateway identity-service profile-service catalog-service booking-service review-service notification-service
docker compose ps
```

## Phát hiện dữ liệu bị xóa

Kiểm tra binlog đang bật:

```powershell
docker compose exec mysql mysql -uroot -N -e "SHOW VARIABLES LIKE 'log_bin%'"
docker compose exec mysql mysql -uroot -N -e "SHOW MASTER STATUS"
docker compose exec mysql ls -l /var/lib/mysql/doan1-bin.*
```

Đọc binlog theo thời gian hoặc vị trí:

```powershell
docker compose exec mysql mysqlbinlog --base64-output=DECODE-ROWS -vv /var/lib/mysql/doan1-bin.<sequence>
```

## Ứng phó khi bị xóa dữ liệu

1. Chặn ghi và giữ chứng cứ, xác nhận không còn writer.
2. Giữ database hiện tại, snapshot/dump và binlog liên quan.
3. Xác định thời điểm xóa từ binlog.
4. Dựng dữ liệu trong `mysql-recovery` bằng Full Backup + binlog/PITR.
5. Dùng chức năng **So sánh dữ liệu** để so primary với recovery.
6. Khôi phục có chọn lọc hoặc cả schema bằng runbook thủ công sau khi đã xác minh.
7. Kiểm tra dữ liệu, sau đó bật lại ứng dụng.
8. Đổi bí mật/khóa liên quan nếu dấu vết cho thấy tài khoản bị lộ.

## Diễn tập restore

Diễn tập chỉ chạy khi Admin bấm **Bắt đầu diễn tập**. Nó chọn Full Backup mới nhất hoặc backupId được chọn, tải và kiểm tra SHA256, xác nhận `mysql-recovery` đang chạy, nạp vào recovery, rồi kiểm tra schema/bảng.

Nếu `mysql-recovery` chưa chạy:

```powershell
docker compose --profile recovery up -d mysql-recovery
```

Diễn tập không ghi MySQL chính.

## Khôi phục PITR từ Admin

Admin có thể chọn Full Backup và thời điểm đích tại tab **Khôi phục PITR**. Thời điểm phải nằm từ lúc tạo Full Backup đến lần archive Binlog mới nhất; backend vẫn kiểm tra lại metadata, checksum, chuỗi Binlog và thời điểm trước khi chạy.

PITR sẽ xóa và dựng lại dữ liệu trên `mysql-recovery` theo thời điểm đã chọn. Giao diện yêu cầu xác nhận rõ thao tác; MySQL chính không bị ghi đè. Thời gian nhập được hiểu theo múi giờ máy đang dùng.

## So sánh dữ liệu

Chức năng so sánh đọc primary và recovery, trả số dòng, checksum theo bảng, khóa chính bị mất/thêm/đổi và nội dung dòng bị mất đã che cột nhạy cảm.

Giới hạn mặc định: 200.000 dòng/bảng, 50 dòng nội dung/bảng, 100 bảng và timeout tổng 60 giây. Bảng không có khóa chính chỉ so số dòng/checksum.

Danh sách cột nhạy cảm được che theo tên, không phân biệt hoa thường: `password`, `hash`, `token`, `secret`, `salt`, `otp`, `refresh`, `api_key`, `key`. Admin phải rà lại danh sách này khi thêm bảng hoặc cột mới.

## Khung nhật ký

Khung nhật ký lưu tối đa 500 dòng trong bộ nhớ của `backup-service`. Dữ liệu mất khi service restart và giao diện polling 5 giây. Không dùng SSE/WebSocket. Khung không ghi nội dung dòng dữ liệu.

Cảnh báo chỉ hiện trong khung nhật ký. Không gửi email hay webhook và không có banner đỏ riêng.

## Khuyến nghị bảo vệ bản sao lưu

- Dùng khóa R2 read-only riêng cho restore khi có thể.
- Dùng bucket/object lock hoặc retention/versioning nếu R2 hỗ trợ và nhà cung cấp đã kích hoạt.
- Sao lưu volume `backup-worker-state` nếu cần giữ manifest/audit; volume không thay thế sao lưu off-site.
- Các cấu hình Object Lock/versioning hiện chưa được cấu hình trong repository.
