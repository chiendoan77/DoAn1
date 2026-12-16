# Backup và Point-in-Time Recovery

## Kiến trúc

- MySQL 8.0 ghi ROW binary log vào `/var/lib/mysql/doan1-bin.*`.
- `backup-service` là Java Spring Boot service; nó dùng tài khoản backup riêng và mount `/var/lib/mysql` ở chế độ read-only để archive binlog đã đóng.
- Full backup dùng `mysqldump --single-transaction --source-data=2 --routines --triggers --events`.
- File gzip được tải lên Cloudflare R2 cùng SHA256.
- Binlog chỉ được upload sau khi MySQL không còn ghi vào file đó.
- Local binlog không bị xóa trước khi archive xác nhận đủ.
- PITR luôn dựng dữ liệu vào `mysql-recovery` trước; Admin có thể xem số dòng theo bảng rồi yêu cầu thay thế đúng một schema trên MySQL chính.
- Khi thay schema chính, service tạo dump rollback trong `backup-worker-state` trước khi drop/create schema. Nếu rollback tự động thất bại, dump rollback được giữ lại trong volume để xử lý thủ công.

## Cấu hình R2

Điền các biến sau trong `.env`:

```env
R2_ACCOUNT_ID=
R2_ACCESS_KEY_ID=
R2_SECRET_ACCESS_KEY=
R2_RESTORE_ACCESS_KEY_ID=
R2_RESTORE_SECRET_ACCESS_KEY=
R2_BUCKET=doan1-backups
R2_ENDPOINT=https://<account-id>.r2.cloudflarestorage.com
R2_REGION=auto
RECOVERY_MYSQL_ROOT_PASSWORD=change_me_recovery_password
MYSQL_BACKUP_USERNAME=doan1_backup
MYSQL_BACKUP_PASSWORD=<strong-random-password>
MYSQL_RESTORE_USERNAME=doan1_restore
MYSQL_RESTORE_PASSWORD=<different-strong-random-password>
```

Không commit `.env`. Bucket không public. Khóa R2 chính cần quyền list/read metadata và put object, không cần quyền delete. Hai khóa `R2_RESTORE_*` tùy chọn để cấp quyền read-only riêng cho luồng restore; nếu bỏ trống, service dùng khóa chính.

MySQL backup dùng tài khoản riêng `MYSQL_BACKUP_USERNAME`, không dùng root. Script tạo tài khoản được chạy tự động khi MySQL khởi tạo datadir mới. Với volume đã tồn tại trước khi thêm script, cần tạo user/grant một lần bằng tài khoản DBA:

```sql
CREATE USER 'doan1_backup'@'%' IDENTIFIED BY '<MYSQL_BACKUP_PASSWORD>';
GRANT LOCK TABLES, RELOAD, REPLICATION CLIENT, SHOW_ROUTINE
ON *.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_identity.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_profile.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_catalog.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_booking.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_notification.* TO 'doan1_backup'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON doan1_review.* TO 'doan1_backup'@'%';
```

Với user backup đã được tạo trước đó trên volume hiện có, thu hẹp quyền bằng `REVOKE SELECT, SHOW VIEW, TRIGGER, EVENT ON *.* FROM 'doan1_backup'@'%';` trước khi áp dụng các grant ở trên.

`MYSQL_RESTORE_USERNAME` là tài khoản vận hành riêng, được cấp toàn quyền trên sáu schema ứng dụng để thay thế schema được chọn; không dùng tài khoản root cho `backup-service`. Script `004-create-restore-user.sh` tự chạy với datadir mới. Với volume MySQL đã tồn tại, sau khi thêm hai biến trên vào `.env`, chạy script một lần:

```powershell
docker compose up -d mysql backup-service
docker compose exec -T mysql bash /docker-entrypoint-initdb.d/004-create-restore-user.sh
```

Giữ nguyên các volume hiện có. Nếu `MYSQL_RESTORE_PASSWORD` để trống thì script bỏ qua và thao tác restore vào MySQL chính bị từ chối.

## Cấu trúc object

```text
doan1-backups/full/doan1-full-<timestamp>.sql.gz
doan1-backups/metadata/doan1-full-<timestamp>.json
doan1-backups/metadata/doan1-full-<timestamp>.sha256
doan1-backups/binlogs/doan1-bin.<sequence>
doan1-backups/metadata/binlog-manifest.json
```

## Khởi động

```powershell
# Khi nâng cấp từ Python worker, dừng container cũ trước; nó không còn nằm trong Compose file nên Compose không tự dừng orphan đó.
# Giữ nguyên volume backup-worker-state và các MySQL volumes.
docker compose up --build -d mysql backup-service api-gateway
docker compose --profile recovery up --build -d mysql-recovery
docker compose ps
docker compose logs -f backup-service
```

`backup-worker-state` được giữ nguyên làm tên volume để bảo toàn `status.json`, audit log và trạng thái local khi chuyển từ Python worker. `backup-service` chạy scheduled full backup và binlog archive ngay khi khởi động, có thể ghi dữ liệu backup lên R2; `backup-service` đổi quyền sở hữu các tệp trạng thái cần ghi trước khi chạy bằng user `mysql`. Không xóa volume.

Tạo backup thủ công qua API Admin:

- `POST /api/admin/backups`
- Hoặc giao diện `/admin/backups`

Kiểm tra:

```powershell
docker compose exec mysql mysql -uroot -p"$env:MYSQL_ROOT_PASSWORD" -N -e "SHOW MASTER STATUS"
docker compose logs --tail=200 backup-service
docker compose exec mysql mysql -uroot -p"$env:MYSQL_ROOT_PASSWORD" -N -e "SHOW VARIABLES LIKE 'log_bin'"
```

## Khôi phục

1. Chạy recovery instance trong Docker profile `recovery`.
2. Chọn Full Backup tại `/admin/backups`.
3. Chọn thời điểm. Service chuẩn hóa UTC và từ chối mục tiêu mới hơn archive mới nhất.
4. Xác nhận restore.
5. Worker tải backup, kiểm tra SHA256, import vào recovery instance rồi replay Binlog.
6. Dữ liệu recovery được kiểm tra trước bất kỳ thao tác thay thế volume MySQL chính.
7. Trong Admin, chọn schema, chọn đúng bản Full Backup/thời điểm đã PITR trên recovery và bấm **Xem trước số dòng**. Preview đếm chính xác từng bảng trên MySQL chính và recovery; schema phải khớp mốc PITR mới nhất.
8. Dừng các ứng dụng đang ghi vào MySQL chính. Nhập lại chính xác tên schema, xác nhận rồi chạy **Ghi đè schema trên MySQL chính**. Service chạy lại PITR từ nguồn đã chọn, lưu dump schema hiện tại để rollback, rồi chỉ thay schema đó. Các schema khác không bị ghi đè.

Ứng dụng không tự dừng traffic ghi; checkbox xác nhận là trách nhiệm của operator. Không chạy restore khi còn writer đang hoạt động. Mỗi preview chỉ dùng một lần và bị vô hiệu hóa khi có tác vụ khác hoặc khi dữ liệu đếm được thay đổi. Lưu ý row counts chỉ đối chiếu lượng dòng, không xác minh nội dung nghiệp vụ. Runtime cutover/restore thực tế vẫn cần diễn tập trên dữ liệu không production trước khi sử dụng.

API:

```json
POST /api/admin/backups/restore
{
  "backupId": "doan1-full-20261209T120000Z",
  "targetTime": "2026-12-09T09:59:59Z",
  "target": "recovery",
  "confirmed": true
}
```

API trả `202` và `jobId`; theo dõi `GET /api/admin/backups/status` đến khi `operationStatus` là `SUCCEEDED` hoặc `FAILED`. Thiếu Binlog, sai SHA hoặc replay lỗi không được báo thành công. Service xác thực snapshot position lấy từ dump, kiểm tra chuỗi Binlog và chỉ replay một lần bằng `mysqlbinlog --stop-datetime`.

## Giới hạn

- Cloudflare R2 đã được kiểm thử với bucket riêng và dữ liệu tổng hợp; trước khi production cần xác minh quyền trên bucket đích và diễn tập restore với cấu hình triển khai thực tế.
- Restore schema chính là thao tác ghi đè có xác nhận, không phải tự động failover; cần dừng writer và xác minh dữ liệu recovery trước.
- Dump rollback được giữ trong volume cục bộ `backup-worker-state`, không phải bản sao off-site. Sao lưu volume này và đảm bảo đủ dung lượng trước khi thao tác.
- Chưa có Object Lock/R2 retention lock.
- Service không tự xóa Full Backup hoặc Binlog trên R2; retention hiện giữ vô thời hạn để tránh xóa dữ liệu mà bản Full Backup còn phụ thuộc.
- MySQL local Binlog hết hạn sau 7 ngày; dữ liệu R2 được giữ vô thời hạn.
