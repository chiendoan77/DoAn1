# Backup và Point-in-Time Recovery

## Chọn quy trình theo sự cố

Ghi mã sự cố, giờ phát hiện và giờ nghi ngờ sai dữ liệu kèm múi giờ. Chỉ định người điều phối, người thao tác và người xác nhận. Nếu chưa rõ host cũ còn nhận ghi hay không, giữ bảo trì và cô lập trước khi chọn nguồn dữ liệu. Xem [biên bản kiểm thử và điều kiện bàn giao](./BACKUP_HANDOVER.md).

### A. Mất một phần dữ liệu, primary vẫn truy cập được

**Đầu vào** gồm UUID nguồn đã xác minh, danh sách khóa hoặc phạm vi nghi thiếu, bản sao trước sự cố và bằng chứng để xác định giao dịch tốt cuối. Cần binlog liên tục nếu chọn PITR.

1. Xác minh quyền, bộ lọc, lịch sử và trạng thái lưu trữ với chủ dịch vụ. Với gói dịch vụ, [tra lịch sử Catalog](#điều-tra-gói-dịch-vụ-không-còn-hiển-thị). Nếu đây là thay đổi hợp lệ, ghi kết luận rồi dừng. Không hoàn tác thao tác lưu trữ qua SQL.
2. Khi cần phục hồi, [chặn ghi](#1-khóa-đường-ghi-và-xác-nhận-nguồn) rồi [giữ snapshot, binlog và thử nạp bản hiện tại](#2-giữ-chứng-cứ-và-thử-đường-quay-lại-khi-nguồn-còn-sống). Nếu nguồn còn thay đổi hoặc chưa có đường quay lại đã kiểm tra, dừng chuyển đổi.
3. Chọn điểm dừng **sau giao dịch tốt cuối và trước giao dịch gây lỗi**. Dựng một bản riêng bằng CLI 1C. Chỉ dùng [Admin PITR](#khôi-phục-pitr-từ-admin) khi còn đường quản trị an toàn và được phép thay toàn bộ dữ liệu recovery của worker. Nếu chỉ có Full trước sự cố, giới hạn kết luận ở snapshot đó.
4. [Đối chiếu](#so-sánh-dữ-liệu) cả hai phía bằng Compare nếu worker kết nối được đúng cặp máy, hoặc kiểm tra độc lập trên các bản sao cô lập. Ghi khóa thiếu, phiên bản, quan hệ phụ thuộc và các thay đổi hợp lệ mới hơn. Khi thiếu bằng chứng hoặc còn xung đột, giữ nguyên cả hai bản và chuyển chủ dịch vụ xét duyệt.
5. Lấy **trạng thái hiện tại** làm nền. Thử bù từng thay đổi đã duyệt trên bản sao mới theo [bước 3–5](#3-dựng-đích-thay-thế-và-đối-soát). Xác nhận phần còn lại không đổi trước khi xin mở ghi.

### B. Mất hoàn toàn MySQL chính

**Đầu vào** gồm máy Docker sạch, bộ recovery độc lập, khóa chỉ đọc, Full Backup và metadata còn trên R2, hồ sơ nguồn đã giữ ngoài máy. PITR cần thêm tọa độ gốc và chuỗi binlog đã xác minh.

1. Cô lập máy cũ và mọi đường ghi, kể cả khi máy có thể tự khởi động lại. Giữ trạng thái hàng đợi và các bằng chứng còn lại. Bỏ qua lệnh cần primary, Admin, Compare và thao tác chuẩn bị binlog.
2. Làm theo [quy trình CLI](#khi-mất-hoàn-toàn-mysql-chính--recovery-độc-lập-1a1c). Chọn **một** chế độ trước khi tạo project. Dùng `FULL_ONLY` để dừng ở snapshot, hoặc `PITR` để nạp Full rồi phát lại đến ranh giới commit đã duyệt. Nếu mốc không chứng minh được, dừng và xin duyệt lại mốc khả thi. Không tự lùi mốc.
3. Giữ kế hoạch và xác nhận đúng UUID. Khi nạp dở, giữ volume DB và audit, dựng project mới. Khi tranh khóa, chờ và xem kết quả của phiên giữ khóa trước khi quyết định thử lại.
4. Đối chiếu `STRUCTURE_VERIFIED`, số dòng, khóa nghiệp vụ và các giao dịch phải có hoặc phải bị loại. Với PITR, so `appliedThrough` với kế hoạch. Ghi khoảng từ mốc đã phục hồi đến lúc ngừng ghi, gồm phần chưa biết. Thiếu bằng chứng thì ghi **chưa xác định**.
5. Giữ bản recovery chuẩn riêng. Chỉ [dựng máy thay thế, chuyển tuyến và mở ghi](#3-dựng-đích-thay-thế-và-đối-soát) sau khi xác nhận máy cũ đã bị cô lập, kết quả đối soát và phần dữ liệu có thể mất đã được duyệt. Khi có lỗi, áp dụng [phương án quay lại](#5-quay-lại) theo trạng thái ghi thực tế.

**Hồ sơ chung** lưu ngoài host sự cố, giới hạn quyền truy cập. Giữ thời gian UTC và offset gốc, UUID và project, backup ID, SHA256, tọa độ và lịch sử nguồn, mốc đã duyệt, planId hoặc jobId, mã thoát, báo cáo, audit, danh sách sai khác, trạng thái hàng đợi, người xác nhận và quyết định mở ghi hoặc dừng. Không đưa khóa, mật khẩu, dump hay nội dung dòng nhạy cảm vào phiếu sự cố.

## Kiến trúc

- MySQL 8.0 ghi ROW binary log tại `/var/lib/mysql/doan1-bin.*`.
- `backup-service` dùng tài khoản backup riêng để dump và archive. Đích diễn tập của worker là `mysql-recovery`.
- Full Backup được nén gzip, tải lên R2 cùng SHA256 và metadata.
- `backup-service` không tự ghi dữ liệu hoặc thay cơ sở dữ liệu trên máy chủ MySQL chính.

Phạm vi gồm `doan1_identity`, `doan1_profile`, `doan1_catalog`, `doan1_booking`, `doan1_notification` và `doan1_review`. Danh sách trong [BackupService.DATABASES](../back-end/backup-service/src/main/java/com/doan1/backup/service/BackupService.java) và [giao diện Compare](../front-end/src/features/admin/view/backup-compare.tsx) được khai báo riêng. [RecoveryPlanner.IMPORTANT](../back-end/backup-service/src/main/java/com/doan1/backup/service/RecoveryPlanner.java) chỉ định một bảng trọng yếu mỗi schema. Khi đổi phạm vi, đối chiếu cả ba nơi, script khởi tạo, quyền backup và recovery, lệnh xuất và bộ diễn tập. Dump không bao gồm tài khoản MySQL hệ thống, tệp ảnh R2 hoặc hàng đợi RabbitMQ.

## Cấu hình R2

Với worker và API Admin, các khóa R2 restore là tùy chọn. Nếu bỏ trống, `backup-service` dùng khóa chính đã cấu hình. Nếu chỉ đặt một khóa, API từ chối cấu hình và yêu cầu đặt đủ cặp. CLI recovery độc lập luôn yêu cầu cặp khóa đọc riêng.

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

Không commit `.env`. Khóa chính cần quyền đọc và ghi object cho backup. Cấp khóa chỉ đọc riêng trước khi giao cho người phục hồi. Truyền mật khẩu MySQL qua `MYSQL_PWD`, không đưa mật khẩu lên command line.

Khi để trống `R2_ENDPOINT`, dùng `R2_ACCOUNT_ID` chỉ gồm chữ cái ASCII, số và dấu gạch ngang để tạo `https://<account>.r2.cloudflarestorage.com`. Nếu đặt endpoint riêng, dùng HTTPS với hostname đã xác minh, có thể kèm cổng, chỉ đường dẫn gốc, không thông tin đăng nhập, query hay fragment. Đặt bucket riêng ở `R2_BUCKET`, vùng mặc định `auto`. Xác minh đúng tài khoản và endpoint trước khi cấp khóa. Không cấp biến khóa ghi cho CLI độc lập.

[Script 002](../docker/mysql/init/002-create-backup-user.sh) tạo hoặc đổi mật khẩu tài khoản backup và cấp `LOCK TABLES`, `RELOAD`, `REPLICATION CLIENT`, `SHOW_ROUTINE` trên `*.*`, cùng `SELECT`, `SHOW VIEW`, `TRIGGER`, `EVENT` trên từng schema trong sáu schema. Quyền vượt quá chỉ đọc, kể cả khi script không cấp `INSERT`, `UPDATE` hay `DELETE`. Script init chạy lúc tạo thư mục dữ liệu mới. Đối chiếu `SHOW GRANTS` cho đúng tài khoản trên máy đang chạy. Script không thu hồi quyền cũ và chạy lại có thể đổi mật khẩu.

**Trước khi bật worker ghi.** Dùng một bucket riêng đã được duyệt cho từng lịch sử MySQL. Với kho cũ thiếu thông tin nguồn, giữ nguyên bản sao và khóa chỉ đọc cho recovery. Cấu hình riêng kho trống và khóa tương ứng cho worker mới, rồi kiểm tra Full Backup đầu tiên và diễn tập trước khi dựa vào chuỗi mới. Không trỏ worker vào kho ảnh. Không xóa hay tự sửa manifest để vượt kiểm tra.

- Worker đối chiếu `@@server_uuid` với `auto.cnf` của volume chỉ đọc và lấy danh sách từ MySQL. Lần đầu chỉ tạo `metadata/binlog-manifest.json` khi bucket trống. Thuộc tính object `source-uuid` xác định máy nguồn. Manifest có thêm `first-binlog` để phát hiện mất đầu chuỗi. Giữ nguyên đường dẫn và cấu trúc JSON. CLI vẫn đọc được bản cũ theo quy trình kiểm tra lịch sử bên dưới.
- Khi gặp `SOURCE_HISTORY_UNCERTAIN` hoặc `BINLOG_NAME_CONFLICT`, dừng ghi và xác minh nguồn. Không tái sử dụng UUID khi dựng primary mới. Tệp trùng tên chỉ được bỏ qua nếu cùng nguồn, cùng dung lượng và cùng SHA256. Các tệp mới dùng điều kiện chưa tồn tại, kể cả khi hoàn thành tải nhiều phần. Chỉ cập nhật manifest nếu ETag vẫn khớp. Nếu kho từ chối điều kiện, kiểm tra cấu hình và khả năng tương thích trước khi thử lại.
- Lần quét đầu sau khởi động đọc lại từng binlog từ R2 để kiểm tra SHA256. Lần sau dùng kết quả đã xác minh trong bộ nhớ khi thông tin nguồn, ETag, SHA256, dung lượng và giờ sửa vẫn khớp. Dự trù băng thông, dung lượng tạm cho file lớn nhất và thời gian quét khi có nhiều file.
- Phương án tách tiền tố theo phiên bản và lịch sử nguồn cần quyết định chuyển đổi riêng theo DEC-022, bao gồm bộ đọc cho đường dẫn cũ. Chưa chuyển đổi bucket hiện có.

## Khi mất hoàn toàn MySQL chính · Recovery độc lập (1A–1C)

Để tập trước với dữ liệu tổng hợp, xem [diễn tập DR-01 đến DR-07 (1D)](./RECOVERY_DRILL.md). Bộ thử dùng kho HTTPS nội bộ và tự tạo các đích trống riêng.

Chọn ngay từ đầu giữa **chỉ kiểm tra đích** (1A), **khôi phục Full Backup** (1B) và **khôi phục đến một giao dịch đã xác minh** (1C). Tạo một project mới với các file Compose tương ứng vì script cấp quyền chỉ chạy khi khởi tạo volume. Khi mất primary, dùng CLI và kho chỉ đọc. Không chạy worker ghi hoặc thao tác chuẩn bị binlog.

Dùng máy sạch, quyền vận hành Docker và bản mã nguồn có `docker/recovery/compose.yml`, target `backup` trong `back-end/Dockerfile` cùng toàn bộ build context `back-end/`. Chuẩn bị trước các image và cache cần thiết nếu máy bị giới hạn mạng. File Compose này chạy riêng, không ghép với `docker-compose.yml`. Dùng project mới mỗi lần để có mạng và volume mới. Không dùng tên project của hệ thống đang phục vụ.

Trong phiên PowerShell riêng tại gốc repo, cấp các biến sau qua kho bí mật hoặc môi trường của tiến trình. Không đưa giá trị bí mật vào lệnh, log hoặc Git.

- `DR_MYSQL_ROOT_PASSWORD` là mật khẩu mới chỉ dùng cho instance này. Chỉ 1A chuyển mật khẩu root cho CLI.
- Với 1B và 1C, chuẩn bị thêm `DR_MYSQL_IMPORT_PASSWORD` riêng, `docker/recovery/compose.r2.yml` và `docker/mysql/recovery/grants.sql`. CLI dùng `doan1_import` với quyền xem danh sách DB và quyền nạp trong sáu schema. Root chỉ kết nối tại DB. Chỉ CLI có thêm mạng ra ngoài cho R2. Giới hạn đường ra theo endpoint tại hạ tầng nếu cần. MySQL chỉ tham gia mạng nội bộ.
- Riêng 1C cần thêm `docker/recovery/compose.pitr.yml` và `docker/mysql/recovery/pitr.sql`. Tài khoản nạp trên đích mới có thêm `UPDATE`, `DELETE` trong sáu schema và `REPLICATION_APPLIER`, `SESSION_VARIABLES_ADMIN` để chạy đầu ra của `mysqlbinlog`. Không cấp các quyền này trên primary.
- `R2_BUCKET` và `R2_ACCOUNT_ID` hoặc `R2_ENDPOINT` HTTPS. Dùng cả `R2_RESTORE_ACCESS_KEY_ID` và `R2_RESTORE_SECRET_ACCESS_KEY` của khóa chỉ đọc riêng (List/Get/Head). Không cấp khóa ghi, mật khẩu primary hay JWT. Khi kiểm thử 1A có thể dùng giá trị mẫu vì CLI không truy cập R2.

**1. Dựng một MySQL mới.** Đặt tên dạng `doan1-dr-<id>`, với ID dài 1–39 ký tự gồm chữ thường, số và dấu gạch ngang, bắt đầu bằng chữ hoặc số. Tắt tự nạp `.env` của dự án. Giữ lại tên project cho toàn bộ lần chạy.

```powershell
$env:COMPOSE_DISABLE_ENV_FILE = '1'
$project = 'doan1-dr-' + [guid]::NewGuid().ToString('N')
$dc = @('compose', '-p', $project, '-f', 'docker/recovery/compose.yml')
$mode = Read-Host 'Nhập CHECK, FULL_ONLY hoặc PITR'
if ($mode -notin @('CHECK','FULL_ONLY','PITR')) { throw 'Chế độ không hợp lệ' }
if ($mode -ne 'CHECK') { $dc += @('-f', 'docker/recovery/compose.r2.yml') }
if ($mode -eq 'PITR') { $dc += @('-f', 'docker/recovery/compose.pitr.yml') }
docker @dc --profile check config -q
if ($LASTEXITCODE -ne 0) { throw 'Cấu hình Compose lỗi' }
docker @dc build recovery-cli
if ($LASTEXITCODE -ne 0) { throw 'Build CLI lỗi' }
docker @dc up -d --wait recovery-db
if ($LASTEXITCODE -ne 0) { throw 'MySQL recovery chưa sẵn sàng' }
```

**2. Ghi nhận đích lúc khởi tạo.** Dịch vụ `recovery-db` mang tên mạng `mysql-recovery`. Kiểm tra mạng nội bộ chỉ có container DB của project mới, không có cổng chuyển tiếp ra host. Lấy UUID từ file của DB qua Docker, độc lập với kết nối TCP của CLI. Lưu project và UUID vào hồ sơ sự cố. Nếu phải chạy lại trên cùng instance, dùng UUID đã lưu, không lấy lại để vượt qua lỗi không khớp.

```powershell
$dbId = docker @dc ps -q recovery-db
if ($LASTEXITCODE -ne 0 -or !$dbId) { throw 'Không tìm thấy MySQL recovery' }
$network = docker network inspect "${project}_isolated" | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or !$network.Internal -or
    (@($network.Containers.PSObject.Properties.Name) -join ',') -ne $dbId) {
    throw 'Mạng chưa cách ly hoặc có container khác'
}
docker @dc ps
if ($LASTEXITCODE) { throw 'Không đọc được danh sách dịch vụ' }
$pin = docker @dc exec -T recovery-db cat /var/lib/mysql/auto.cnf |
    Select-String '^server-uuid=([0-9a-f-]+)$'
if ($LASTEXITCODE -ne 0 -or @($pin).Count -ne 1) { throw 'Không xác định được UUID' }
$env:RECOVERY_EXPECTED_UUID = $pin.Matches[0].Groups[1].Value
Write-Output "$project $env:RECOVERY_EXPECTED_UUID"
```

**3. Kiểm tra đích.** Chỉ tiếp tục nếu bước trên thành công và không publish cổng MySQL ra host. CLI chạy một lần, không khởi động Spring Web, scheduler, Gateway hoặc Identity.

```powershell
docker @dc run --rm -T --no-deps recovery-cli
if ($LASTEXITCODE -ne 0) { throw 'Dừng tại bước kiểm tra recovery' }
```

| Mã thoát | Xử lý |
|---|---|
| 0 · `RECOVERY_CHECK_OK` | Ghi nhận project, UUID, thời điểm và người kiểm tra. `r2=configuration-only` chỉ xác nhận cấu hình đầu vào. Lệnh `check` chưa đọc R2. |
| 1 · `RECOVERY_TARGET_REJECTED` hoặc `RECOVERY_FAILED` | Kiểm tra UUID, hostname theo project, tài khoản, kết nối, khóa và schema ngoài bốn schema hệ thống. Thiếu quyền `SHOW DATABASES` sẽ bị chặn vì không thể xác nhận đích trống. Nếu có dữ liệu, giữ nguyên đích và dựng project mới. |
| 2 · `RECOVERY_CONFIG_ERROR` | Kiểm tra biến bắt buộc, tên project và lệnh `recovery check`. Không truyền hostname tùy ý hoặc dùng khóa ghi thay khóa đọc. |

Lệnh chỉ thử lấy khóa MySQL `doan1_recovery` trong phiên kiểm tra. Khóa được nhả khi phiên kết thúc. Kết quả không dành riêng đích cho tác vụ sau. Nếu chỉ kiểm tra 1A, dừng tại đây. `docker @dc down` dừng project và giữ volume. Không dùng `-v`.

Nếu đã chọn `PITR`, chuyển thẳng tới mục **Phục hồi theo thời điểm từ R2 (1C)**. Không nạp `FULL_ONLY` trước.

### Tải và nạp Full Backup từ R2 (1B)

**4. Chọn bản sao.** Dùng tiếp `$dc` và UUID đã ghi nhận khi tạo đích. Chỉ cấp khóa có quyền đọc bucket thử nghiệm hoặc bucket được phép phục hồi. CLI không thể chứng minh khóa đã bị chặn quyền ghi. Kiểm tra quyền ở phía nhà cung cấp và xác minh nguồn gốc bản sao độc lập. SHA256 nằm cùng kho chỉ dùng để đối chiếu nội dung.

```powershell
docker @dc run --rm -T --no-deps recovery-cli recovery list
if ($LASTEXITCODE -ne 0) { throw 'Không đọc được danh sách R2' }
$backupId = Read-Host 'Nhập đúng backupId cần phục hồi'
$plan = docker @dc run --rm -T --no-deps recovery-cli recovery plan FULL_ONLY $backupId | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or !$plan.planId) { throw 'Không lập được kế hoạch' }
$plan | ConvertTo-Json -Depth 5
```

`AVAILABLE` chỉ xác nhận metadata hợp lệ. `LEGACY_INCOMPLETE` là bản thiếu trường bắt buộc. `INVALID`, `INVALID_KEY`, `UNSUPPORTED_VERSION` và `UNAVAILABLE` lần lượt báo metadata lỗi, tên sai, phiên bản chưa hỗ trợ và object đã biến mất. Không tự đổi sang bản khác.

`plan` đọc `metadata/<id>.json` phiên bản 1 và `full/<id>.sql.gz`, kiểm tra kích thước, SHA256, gzip và danh sách bảng trong dump của dự án. Dự trù dung lượng tạm cho cả file nén lẫn SQL giải nén và dung lượng volume MySQL riêng. Kiểm tra project, UUID, bucket, ID, hash, hai key, sáu schema, các bảng và cảnh báo trước khi duyệt. Việc rà soát cấu trúc trước khi nạp không xác nhận mọi câu SQL có thể thực thi. Dump chứa routine, trigger, event hoặc quyền đặc biệt có thể bị tài khoản giới hạn từ chối.

**5. Chỉ nạp sau khi duyệt kế hoạch.** Nhập lại `planId` đã duyệt. Nếu đích hoặc object đổi, dừng và xem xét lại. Không tự động chấp thuận kết quả của lần lập kế hoạch kế tiếp.

```powershell
if ($mode -ne 'FULL_ONLY') { throw 'Sai chế độ nạp Full' }
$approved = Read-Host 'Nhập planId đã kiểm tra'
if ($approved -cne $plan.planId -or $plan.targetUuid -cne $env:RECOVERY_EXPECTED_UUID) { throw 'Sai xác nhận' }
$report = docker @dc run --rm -T --no-deps recovery-cli recovery restore FULL_ONLY $backupId `
    --confirm-plan $approved --confirm-target $env:RECOVERY_EXPECTED_UUID | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or $report.status -ne 'STRUCTURE_VERIFIED') { throw 'Giữ nguyên đích và nhật ký để điều tra' }
$report | ConvertTo-Json -Depth 8
```

`restore` tải lại đúng hai object và kiểm tra lại thuộc tính của chúng sau khi giải nén. Nếu nhận `OBJECT_CHANGED` hoặc `PLAN_OR_TARGET_CHANGED`, dừng và lập lại kế hoạch sau khi xác minh nguyên nhân. CLI kiểm tra lại đích trống ngay trong phiên MySQL giữ khóa suốt lúc nạp, rồi từ chối kết quả nếu dump để lại giao dịch chưa đóng.

Không cần manifest, binlog, volume cũ hoặc primary. `FULL_ONLY` dừng ở snapshot của dump. `createdAt` là lúc tạo metadata sau khi nén. Tọa độ binlog nếu có chỉ để ghi nhận. **Giao dịch sau snapshot chưa được khôi phục.**

**6. Đối chiếu kết quả và cô lập đích.** Chỉ chấp nhận mã thoát 0 kèm `STRUCTURE_VERIFIED`. CLI đối chiếu tên bảng, kiểm tra từng lịch sử Flyway có dữ liệu và không có bản ghi thất bại, rồi báo số dòng của `accounts`, `provider_profiles`, `service_packages`, `bookings`, `notifications` và `reviews`. Đối chiếu các số này và dữ liệu mẫu với bằng chứng độc lập. Chưa tự xác minh tính đầy đủ nghiệp vụ hoặc chuyển ứng dụng sang đích.

Sau khi bắt đầu nạp, volume `recovery-audit` giữ file `attempt-<uuid>.log`. Dòng đầu là `INCOMPLETE`. Chỉ lần nạp và kiểm tra thành công mới có thêm dòng `STRUCTURE_VERIFIED`. Khi có lỗi hoặc bị ngắt, giữ cả volume dữ liệu và nhật ký, không xóa schema, không dùng lại đích. Khởi tạo project và UUID mới cho lần thử sau.

Nếu CLI báo `Recovery lock unavailable`, phiên đó chưa nạp dữ liệu. Chờ phiên giữ khóa kết thúc rồi đọc nhật ký của đích. Chỉ phiên tự tạo tệp nhật ký và gặp lỗi trước khi ghi xong `STRUCTURE_VERIFIED` mới báo `RECOVERY_INCOMPLETE`. Nếu tiến trình bị dừng đột ngột, vẫn kiểm tra tệp dù không thấy cảnh báo trên màn hình.

```powershell
docker @dc run --rm -T --no-deps --entrypoint cat recovery-cli "/var/lib/backup-worker/attempt-$env:RECOVERY_EXPECTED_UUID.log"
if ($LASTEXITCODE) { throw 'Chưa đọc được audit, giữ nguyên project để điều tra' }
# Sau khi thu thập bằng chứng và hoàn tất đối chiếu, dừng project và giữ volume
docker @dc --profile check down
if ($LASTEXITCODE) { throw 'Kiểm tra lại trạng thái project và volume' }
```

### Phục hồi theo thời điểm từ R2 (1C)

**4. Xác định điểm dừng.** Sau các bước 1–3 với `PITR`, chọn bản sao có tọa độ trong metadata trùng header dump. Kiểm tra độc lập lịch sử nguồn và việc khởi tạo lại primary. Đặc biệt với bản cũ có `sourceUuid` trống, đối chiếu hồ sơ vận hành, mã máy chủ, thứ tự file, tọa độ và checksum đã lưu riêng. Nếu có dấu hiệu trộn chuỗi chưa giải quyết, dừng PITR. Mã server có thể được dùng lại sau khi dựng lại máy.

```powershell
if ($mode -ne 'PITR') { throw 'Phải tạo project PITR mới từ bước 1' }
$cli = @('run','--rm','-T','--no-deps','recovery-cli','recovery')
docker @dc @cli list
if ($LASTEXITCODE -ne 0) { throw 'Không đọc được R2' }
$backupId = Read-Host 'Nhập backupId đã đối chiếu'
$target = Read-Host 'Nhập ISO 8601 có múi giờ hoặc doan1-bin.NNNNNN:position'
$plan = docker @dc @cli plan PITR $backupId --target $target | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or !$plan.planId) { throw 'Chưa chứng minh được điểm dừng' }
$plan | ConvertTo-Json -Depth 8
```

- `2026-12-27T02:45:59+07:00` và `2026-12-26T19:45:59Z` là cùng mốc. CLI dùng thời gian commit trong binlog, chuẩn hóa UTC. Mốc tròn giây xét cả giây đó. Nếu nhiều giao dịch cùng giây đích, `AMBIGUOUS_SECOND` yêu cầu chọn vị trí. Với phần lẻ giây khác 0, lấy các commit không muộn hơn mốc đó. Tra theo giờ cần thêm giao dịch sau mốc làm bằng chứng, có thể phải tải thêm file. File chỉ dùng làm bằng chứng không được phát lại.
- `doan1-bin.000005:656` là ví dụ vị trí **kết thúc giao dịch tốt**, cũng có thể là đầu giao dịch xấu tiếp theo. Sự kiện bắt đầu ở 656 bị loại. Không sao chép vị trí này sang bản sao khác. [MySQL hướng dẫn chọn vị trí sự kiện](https://dev.mysql.com/doc/refman/8.0/en/point-in-time-recovery-positions.html) và [quy định của mysqlbinlog](https://dev.mysql.com/doc/refman/8.0/en/mysqlbinlog.html).
- Đối chiếu `replay.target`, `stopFile`, `stopPosition`, `lastCommitUtc`, `transactions`, `archives`, SHA256 bản đầy đủ, UUID và project. Thời điểm tải lên R2 và `createdAt` không xác định điểm dừng. Dự trù dung lượng cho file nén, SQL, các binlog tải về, phần SQL phát lại và volume MySQL.
- Trong định dạng dự án, ID chứa giây UTC khi bắt đầu tạo dump. `createdAt` được ghi sau khi nén. Nếu thời gian trong binlog mâu thuẫn với hai giới hạn này, kiểm tra lịch sử tạo lại máy và đồng hồ nguồn trước khi tiếp tục. Không sửa thời gian trong metadata để bỏ qua lỗi.

**5. Phê duyệt và khôi phục.** CLI tải lại bản đầy đủ và các file cần thiết trực tiếp theo key. Không đọc manifest, không gọi primary, không yêu cầu khóa ghi. CLI dùng một lần chạy `mysqlbinlog` trên các file đã xác minh. Dump và phần phát lại chạy trong một phiên MySQL giữ khóa cho đến sau truy vấn kiểm tra.

```powershell
$approved = Read-Host 'Nhập planId PITR đã kiểm tra'
if ($approved -cne $plan.planId -or $plan.targetUuid -cne $env:RECOVERY_EXPECTED_UUID) { throw 'Sai xác nhận' }
$report = docker @dc @cli restore PITR $backupId --target $target `
    --confirm-plan $approved --confirm-target $env:RECOVERY_EXPECTED_UUID | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or $report.status -ne 'STRUCTURE_VERIFIED') { throw 'Giữ nguyên đích và audit để điều tra' }
$report | ConvertTo-Json -Depth 8
```

**6. Kiểm chứng.** Đọc `appliedThrough` và so với điểm dừng đã duyệt. Đối chiếu bản ghi tốt cuối cùng, bản ghi bị xóa nhầm và giao dịch sau điểm dừng qua nguồn bằng chứng độc lập. Xử lý volume và lỗi như bước 6 của 1B. Không nạp chồng, tự chuyển kết nối hoặc coi `STRUCTURE_VERIFIED` là phê duyệt mở ghi.

**Giới hạn 1C.** Hỗ trợ binlog MySQL 8.0 ROW, CRC32, GTID ẩn danh, lịch sử liên tục như cấu hình dự án. CLI xác minh giao dịch ROW đã commit và một số DDL đơn giản trong schema đang dùng như thêm cột, tạo hoặc bỏ index, truncate. Thao tác tài khoản, schema ngoài phạm vi, DDL khác, nén giao dịch và định dạng chưa nhận diện đều bị từ chối khi nằm trong phần cần nạp. Không bỏ qua từng sự kiện để vượt lỗi.

Nếu thiếu file đầu, đứt chuỗi, sai hash, không xác minh được nguồn hoặc điểm dừng, CLI dừng trước khi nạp. Xem `lastVerified` khi có và lập kế hoạch mới với vị trí đã chứng minh sớm hơn hoặc chọn `FULL_ONLY`. Phần đuôi binlog chưa lên R2 có thể đã mất cùng primary. Khoảng dữ liệu mất thực tế chưa xác định.

## Điều tra gói dịch vụ không còn hiển thị

1. Ghi nhận mã gói, thời điểm kèm múi giờ và màn hình đang xem. Kiểm tra bộ lọc, quyền sở hữu, trạng thái duyệt, danh mục và đình chỉ nhà cung cấp. Gói bị ẩn chưa đủ để kết luận mất dữ liệu.
2. Admin nhập UUID ở **Kiểm duyệt gói dịch vụ** để tra lịch sử, hoặc gọi `GET /api/admin/packages/{id}/history`. Kiểm tra `DELETED`, `actorId`, `packageVersion` và `createdAt`. Tài khoản thao tác nằm ở `doan1_catalog.package_history.actor_id`. Trường này khác mã hồ sơ nhà cung cấp. Không suy ra tài khoản ứng dụng từ tài khoản kết nối MySQL hay binlog.
3. Nếu cần đối chiếu trên bản sao được phép đọc, dùng hai truy vấn tham số hóa bên dưới với cùng UUID. Chỉ truy vấn `archived_at` khi schema Catalog đã có Flyway V4. Với bản cũ, bỏ cột đó và kiểm tra lịch sử xóa cứng còn lại.

```sql
SELECT id, owner_account_id, status, version, archived_at
FROM doan1_catalog.service_packages WHERE id = ?;

SELECT package_id, action, actor_id, package_version, created_at
FROM doan1_catalog.package_history WHERE package_id = ?
ORDER BY created_at, package_version;
```

4. Từ V4, một lần lưu trữ hợp lệ giữ dòng với `archived_at` khác NULL, có `DELETED` cùng phiên bản. Trước V4, dòng có thể đã bị xóa hẳn nhưng vẫn còn `DELETED`. Ghi nhận bằng chứng và kiểm tra lịch hẹn liên quan qua Booking. Không tự tạo lại gói hay đặt `archived_at` về NULL. Nếu thiếu bằng chứng hoặc dữ liệu mâu thuẫn, giữ nguyên nguồn, so sánh bản recovery ở mốc liên quan và chuyển chủ sở hữu Catalog xét duyệt.

## Chặn ghi và thay MySQL an toàn (giai đoạn 2)

Quy trình cho người vận hành theo DEC-027. [Diễn tập DR-08 đến DR-13](./RECOVERY_DRILL.md) dùng dữ liệu mẫu. CLI chỉ dựng vào recovery. Giữ nguyên primary, volume cũ và bản recovery đã xác minh. Không nạp đè, không xóa schema, không đổi kết nối ứng dụng chỉ dựa vào `STRUCTURE_VERIFIED`.

| Sự cố | Quyết định và phạm vi |
|---|---|
| Primary còn sống, thiếu một số dòng | Lấy trạng thái hiện tại làm nền. Dựng recovery ngay trước giao dịch gây lỗi. So sánh khóa, phiên bản, bản ghi phụ thuộc và giao dịch hợp lệ phát sinh sau đó. Chủ dịch vụ duyệt từng khóa và xử lý xung đột. Thử bù đúng các dòng thiếu trên bản sao mới, đối chiếu toàn bộ phần còn lại. |
| Mất hoàn toàn primary | Cô lập host, volume, tuyến mạng và cơ chế tự khởi động của máy cũ kể cả khi nó hoạt động trở lại. Bỏ qua mọi lệnh cần primary. Dùng 1A–1C, giữ bản dựng chuẩn và mốc cuối đã xác minh. Ghi rõ khoảng chưa có binlog, cần phê duyệt rủi ro mất dữ liệu trước khi chuyển. |
| Còn primary, cần thay toàn bộ | Giữ snapshot hiện tại và thử nạp lại trên máy riêng. Liệt kê thay đổi giữa mốc PITR và thời điểm khóa. Phải bù giao dịch hợp lệ hoặc có phê duyệt rõ phần mất trước khi dùng bản cũ hơn. |

### 1. Khóa đường ghi và xác nhận nguồn

1. Ghi mã sự cố, người điều phối, chủ dịch vụ, múi giờ, thời điểm phát hiện, project Docker, UUID và endpoint từng máy. Giữ nhật ký ngoài máy gặp sự cố. Ngăn tự khởi động lại, chuyển ingress sang bảo trì, đóng cổng truy cập trực tiếp và kết nối DB từ máy chủ, công cụ quản trị, CI, cron, replica và tác vụ nhập liệu. Giữ một đường điều khiển độc lập có xác thực cho người vận hành.
2. Dừng lịch backup và thao tác archive có thể xoay log. Chặn yêu cầu mới, dừng lịch nền và publisher, chờ giao dịch đang chạy, ghi nhận confirm, ack, unacked, retry và DLQ từng hàng đợi trước khi dừng consumer. Không purge RabbitMQ. Với Compose mặc định, sau khi xác nhận đúng project và xử lý tác vụ đang chạy, dừng các container dưới đây. Dừng cả frontend và nginx nếu đang dùng. Kiểm tra riêng các bản sao chạy ngoài project.

```powershell
docker compose stop backup-service api-gateway
if ($LASTEXITCODE) { throw 'Không xác nhận được trạng thái gateway và backup' }
docker compose stop identity-service profile-service catalog-service booking-service review-service notification-service
if ($LASTEXITCODE) { throw 'Chưa dừng đủ dịch vụ' }
docker compose ps --all
if ($LASTEXITCODE) { throw 'Chưa xác minh được các dịch vụ đã dừng' }
```

3. Sau khi Gateway và Identity dừng, dùng CLI độc lập ở mục 1A–1C và phiên quản trị DB riêng. Không dựa vào trang Admin. Chỉ sử dụng GUI nếu đã kiểm chứng đường quản trị xác thực tách biệt và các đường ghi nghiệp vụ đều bị chặn.
4. Nếu nguồn còn sống, kiểm tra UUID qua phiên quản trị đã định danh. Ghi lại cờ ban đầu, dừng tác vụ MySQL Event Scheduler và luồng sao chép ghi vào máy này nếu có theo quy trình của hệ thống. Xác định giao dịch dài, chờ commit hoặc xử lý theo quyết định của chủ dịch vụ. Sau đó đặt `SET GLOBAL super_read_only=ON` trên đúng nguồn đã duyệt. Duy trì chặn mạng và giám sát khởi động lại vì cờ này có thể mất hiệu lực. Dùng các truy vấn dưới đây trước và sau khi khóa.

```sql
SELECT @@server_uuid, @@global.read_only, @@global.super_read_only, @@global.event_scheduler;
SELECT trx_id, trx_started, trx_state, trx_rows_modified FROM information_schema.innodb_trx;
SELECT ID, USER, HOST, DB, COMMAND, TIME, STATE FROM information_schema.processlist;
SHOW MASTER STATUS;
SHOW BINARY LOGS;
```

5. Chỉ tiếp tục khi cả hai cờ đọc bằng 1, không còn giao dịch ghi, không có client ghi ngoài dự kiến, các lần thử HTTP bị chặn và tên file cùng vị trí binlog đứng yên qua nhiều lần lấy mẫu bao phủ kỳ chạy job và retry. Đối chiếu cả hàng đợi, số lần giao lại và nhật ký kết nối. Nếu vẫn có ghi hoặc chưa xác định được ai có thể ghi, giữ bảo trì và điều tra.

### 2. Giữ chứng cứ và thử đường quay lại khi nguồn còn sống

- Trước mọi thao tác xoay hoặc dọn log, lưu snapshot nhất quán của ổ dữ liệu cùng index và các binlog liên quan ra vùng mã hóa, hạn chế quyền và chống ghi đè. Ghi UUID, phiên bản, kích thước, SHA256, tọa độ và thời gian UTC. Giữ riêng bản pháp chứng. Phân tích bản sao bằng `mysqlbinlog` tương thích trên máy công cụ cô lập, kiểm tra cả ranh giới giao dịch. Không ghi nội dung dòng nhạy cảm vào báo cáo.
- Xuất riêng sáu schema nghiệp vụ từ máy đã khóa. Ví dụ cho Compose chuẩn cần `$SourceProject` lấy từ hồ sơ, biến môi trường `MYSQL_PWD` của phiên quản trị từ kho bí mật, `$ExpectedUuid` đã đối chiếu độc lập và `$EvidenceDir` là thư mục bảo mật có sẵn ngoài repository và volume MySQL. Không chuyển SQL qua luồng văn bản PowerShell.

```powershell
if (!$SourceProject -or !$env:MYSQL_PWD -or !$ExpectedUuid -or !$EvidenceDir) { throw 'Thiếu thông tin vụ việc' }
$sourceCompose = @('compose','-p',$SourceProject,'-f','docker-compose.yml')
$src = docker @sourceCompose ps -q mysql
if ($LASTEXITCODE -or @($src).Count -ne 1 -or $src -notmatch '^[0-9a-f]{64}$') { throw 'Sai nguồn' }
function Get-FrozenSourceMark {
    $current = docker @sourceCompose ps -q mysql
    if ($LASTEXITCODE -or @($current).Count -ne 1 -or $current -cne $src) { throw 'Container nguồn đã đổi' }
    $state = docker @sourceCompose exec -T -e MYSQL_PWD mysql mysql --protocol=socket -uroot -N -B -e 'SELECT @@server_uuid,@@global.super_read_only,@@global.read_only; SHOW MASTER STATUS'
    if ($LASTEXITCODE -or $state.Count -ne 2 -or $state[0] -ne "$ExpectedUuid`t1`t1") { throw 'Nguồn chưa khóa hoặc sai UUID' }
    return $state[1]
}
$mark = Get-FrozenSourceMark
$id = [guid]::NewGuid().ToString('N')
$dump = Join-Path $EvidenceDir "rollback-$id.sql"
$inside = "/tmp/rollback-$id.sql"
docker @sourceCompose exec -T -e MYSQL_PWD mysql mysqldump -uroot --single-transaction --source-data=2 --set-gtid-purged=OFF `
    --default-character-set=utf8mb4 --no-tablespaces --routines --triggers --events --hex-blob `
    --skip-add-drop-table "--result-file=$inside" --databases doan1_identity doan1_profile doan1_catalog doan1_booking doan1_notification doan1_review
if ($LASTEXITCODE -or (Get-FrozenSourceMark) -ne $mark) { throw 'Dump lỗi hoặc nguồn thay đổi' }
$sha = docker exec $src sha256sum $inside
if ($LASTEXITCODE -or !$sha) { throw 'Không tính được SHA256 gốc' }
docker cp "${src}:$inside" $dump
if ($LASTEXITCODE -or (Get-Item -LiteralPath $dump -ErrorAction Stop).Length -le 0) { throw 'Bản sao thiếu' }
if ((Get-FileHash -LiteralPath $dump -Algorithm SHA256 -ErrorAction Stop).Hash -ne ($sha -split ' ')[0]) { throw 'Sai SHA256' }
$mark
$sha
```

Ghi nhận kết quả và bảo vệ bản tạm trong container theo quy định lưu giữ, đóng phiên chứa bí mật. Kiểm tra file UTF-8 hợp lệ, dòng kết thúc dump và đúng một tọa độ trong chú thích `CHANGE MASTER TO` hoặc `CHANGE REPLICATION SOURCE TO` khớp tên file và vị trí của `$mark`. Kiểm tra các lệnh DDL, DEFINER, trigger, event và schema trong dump trước khi cấp phép nạp. Trên máy trống riêng, tính lại SHA256 rồi nạp file bằng chuyển hướng nhị phân trong môi trường MySQL với `--binary-mode --default-character-set=utf8mb4`, không dùng `--force`. Kiểm tra mã thoát và đối chiếu dữ liệu với nguồn đã khóa. Nếu không thử nạp thành công, dừng chuyển đổi.

**Thử trước trên dữ liệu mẫu.** Chạy [bài kiểm tra xuất và nạp lại bằng PowerShell](./RECOVERY_DRILL.md#xuất-và-nạp-lại-bản-sao-bằng-powershell). Script kiểm tra tên, UUID, container, đích trống và SHA256 trước khi nạp. Đích thử riêng biệt với cả primary lẫn đích của Admin. Không sửa tên dịch vụ trong script để nạp dữ liệu thật.

Dùng `exec -T` để tắt cấp TTY mặc định của [Docker Compose exec](https://docs.docker.com/reference/cli/docker/compose/exec/). PowerShell chỉ chuyển tên file và kiểm tra kết quả. `mysqldump --result-file` ghi file trong container, `docker cp` sao chép file, shell trong container đích mở file cho MySQL. Không dùng `Get-Content ... | mysql` và không ghép stderr vào dump. Cách chuyển hướng stdout của chương trình ngoài đã thay đổi từ PowerShell 7.4, xem [tài liệu chuyển hướng của Microsoft](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.core/about/about_redirection).

### 3. Dựng đích thay thế và đối soát

- Dùng máy MySQL mới, cô lập mạng ứng dụng, UUID và volume mới, phiên bản và cấu hình tương thích, binlog ROW, scheduler tắt. Tạo schema và tài khoản theo `docker/mysql/init` với bí mật riêng. Kiểm tra `SHOW GRANTS`, thử đọc bằng từng tài khoản và xác nhận bị từ chối đọc chéo. Không phục hồi tài khoản từ schema hệ thống cũ.
- Với bản dựng trên recovery, xuất lại đúng sáu schema đã kiểm chứng qua quy trình vận hành được duyệt. Giữ riêng tọa độ gốc trong kế hoạch recovery. Tọa độ trên máy dựng lại, nếu có, chỉ thuộc máy đó. Tính SHA256 và thử nạp như ở bước 2, chỉ cho phiên nạp tiếp cận máy mới. Khóa ghi lại sau nạp. Nếu lỗi, giữ bằng chứng và dựng đích trống khác.
- Theo DEC-013, kiểm tra tên bảng, lịch sử Flyway (phiên bản, checksum, success), validate bằng đúng phiên bản từng dịch vụ trên bản thử cô lập. Kiểm tra số dòng, khóa và dữ liệu quan trọng, đối chiếu tài khoản đang hoạt động hoặc bị khóa, hồ sơ, gói, booking và review với chủ dịch vụ. So sánh bằng công cụ vận hành độc lập. Bảng bị bỏ qua hoặc kết quả Compare bị giới hạn cần kiểm tra riêng.
- Theo DEC-012, đối chiếu event ID của outbox với confirm, hàng đợi, bản ghi xử lý và thông báo, bao gồm tác động tới Profile và Catalog. Lập danh sách sự kiện cần bù, đã nhận hoặc chưa rõ. Giữ các sự kiện chưa rõ để điều tra. Đối chiếu lịch sử nhà cung cấp email trước khi gửi lại, kể cả khi DB mất bản ghi. Kiểm tra object ảnh R2, khóa, phiên bản, quyền đọc và nội dung tương ứng. Không phát lại đồng loạt hay gửi thử ra ngoài.
- Ghi biên bản gồm UUID nguồn và đích, SHA256, mốc đã xác minh, chênh lệch được chấp thuận, bằng chứng thử quay lại và người duyệt. Chủ dịch vụ duyệt dữ liệu, người vận hành thứ hai xác nhận cách ly. Cần phê duyệt riêng việc đổi kết nối và mở ghi.

### 4. Chuyển từng bước và giữ một nguồn ghi

1. Giữ khóa nguồn cũ. Đối chiếu UUID đích và ghi tọa độ ngay trước chuyển. Sáu biến `*_DB_URL` và `MYSQL_HOST` của worker trỏ tới `mysql` trong Compose hiện tại. Chuẩn bị cấu hình triển khai riêng, kiểm tra cả DNS, pool kết nối, kiểm tra sức khỏe và `depends_on` để máy cũ không tự chạy lại. Thay đổi biến môi trường cần tạo lại container. Không chạy toàn bộ stack khi chưa chặn được các luồng ghi tự động.
2. Khi đích còn khóa, thử đọc bằng từng tài khoản qua tuyến mới và đối chiếu UUID. Nếu chưa thể vô hiệu job, migration tự động, publisher hoặc consumer, giữ ứng dụng dừng và dùng phiên kiểm tra riêng. Chỉ sau khi được duyệt và mọi máy khác đã cô lập mới cho phép một giao dịch kiểm soát trên đích. Kiểm tra commit, đọc lại, binlog, outbox và tác động bên ngoài. Ghi nhận cả thay đổi tự động là lần ghi mới.
3. Dùng bucket backup riêng tư mới và volume `backup-worker-state` mới cho nguồn mới. Các khóa `binlogs/doan1-bin.*` có thể trùng giữa hai máy. Kiểm tra quyền độc lập, không dùng chung bucket ảnh. Giữ nguyên kho cũ. Tạo Full Backup mới, kiểm chứng SHA256, tọa độ và chuỗi log kế tiếp bằng một lượt phục hồi thử. Nếu chưa tách được kho, giữ worker dừng và chưa mở lưu lượng.
4. Mở dần dịch vụ đọc, consumer đã đối soát, publisher, job và lưu lượng bên ngoài theo từng nhóm được duyệt. Theo dõi lỗi, số lần xử lý trùng, backlog, độ trễ backup và chỉ số ghi của cả hai máy. Nếu có sai lệch, trở lại bảo trì ngay.

### 5. Quay lại

- **Chưa có lần ghi mới**. Khóa cả hai phía. Xác minh lại UUID, tọa độ và trạng thái nghiệp vụ. Nếu nguồn cũ còn nguyên và được duyệt, chuyển tuyến về đó ở chế độ chỉ đọc rồi kiểm tra lại trước khi cho phép ghi. Nếu nguồn cũ vẫn thiếu dòng, giữ bảo trì.
- **Đã có ghi hoặc chưa chứng minh được trạng thái**. Không chuyển thẳng về máy cũ. Khóa lại, giữ snapshot và binlog đích, lập chênh lệch từ mốc trước chuyển, gồm giao dịch, outbox, ack và các tác động ngoài DB. Chủ dịch vụ duyệt bù hoặc quyết định xử lý xung đột. Thử trên máy riêng, đối chiếu rồi thực hiện lại bước 3–4.
- **Máy cũ đã mất**. Dựng đích khác từ bản chuẩn và áp dụng chênh lệch đã duyệt nếu có. Giữ nguyên đích lỗi để điều tra. Không mở ghi khi chưa xác định được dữ liệu cần bù hoặc chưa ngăn được hai nguồn cùng nhận ghi. Nếu phát hiện lộ tài khoản, cô lập và thay khóa liên quan trước khi mở lại.

## Diễn tập restore

**Trước khi bắt đầu**, xác nhận có thể thay dữ liệu trên `mysql-recovery`. Diễn tập sẽ xóa và tạo lại sáu schema nghiệp vụ trên đích dùng chung. Không chạy khi còn cần giữ dữ liệu điều tra. Chọn bản sao theo mã hoặc dùng bản mới nhất, bấm **Bắt đầu diễn tập** và gõ `DIEN TAP`. API yêu cầu `confirmed=true`. Luồng này không cần truy vấn primary để đối chiếu. Khi mất Gateway hoặc không đăng nhập được, dùng [diễn tập độc lập](./RECOVERY_DRILL.md).

Nếu `mysql-recovery` chưa chạy:

```powershell
docker compose --profile recovery up -d --wait mysql-recovery
if ($LASTEXITCODE) { throw 'MySQL recovery chưa sẵn sàng' }
```

**Bảo vệ đích dùng chung.** Đích Admin theo Compose là `mysql-recovery:3306`, MySQL `server_id=2`, khác host primary. Worker giữ khóa MySQL `doan1_recovery` và kiểm tra quyền sở hữu khóa trên phiên thay dữ liệu. Người điều tra có thể lấy khóa bằng `SELECT GET_LOCK('doan1_recovery',0)` trên recovery và giữ phiên đó. Chỉ bắt đầu điều tra khi nhận 1. Để giữ qua lần khởi động lại, tạo tệp `recovery-investigation.lock` trong thư mục trạng thái của backup-service (mặc định `/var/lib/backup-worker`) trong khi đang giữ khóa. Tệp này chặn diễn tập và PITR qua Admin. Chỉ kết thúc giữ đích khi đã được phép, gỡ đúng tệp đánh dấu và nhả khóa bằng `SELECT RELEASE_LOCK('doan1_recovery')` trong phiên đã lấy khóa. Cơ chế này cần người điều tra chủ động đánh dấu và không ngăn client SQL trực tiếp.

**Bằng chứng theo bản sao.** Full Backup mới có thêm `verification/<backupId>.json` phiên bản 1, tách khỏi metadata cũ. Báo cáo gắn với mã bản sao, SHA256 của tệp nén và tọa độ binlog trong dump. Worker chỉ gắn dấu kiểm tra cấu trúc, số dòng và SHA256 của các dòng theo khóa chính khi tọa độ dump khớp với mốc trước khi xuất và các mốc quan sát trên cùng máy không đổi trong quá trình đọc. Dữ liệu dòng không được lưu trong báo cáo. Nếu nguồn thay đổi, bảng không có khóa chính hoặc không hoàn tất lượt đọc bằng chứng trong 60 giây, báo cáo chỉ đánh dấu `INVENTORY_ONLY`. Kho R2 cần cho phép ghi và đọc tiền tố mới.

**Đọc kết quả.** Đối chiếu `jobId` lúc gửi yêu cầu với kết quả gần nhất. Mỗi kết quả có `drillId` riêng. Lịch sử lưu ở `drill-history.jsonl` trong thư mục trạng thái, gồm thời lượng, bước lỗi nếu có và mức kiểm chứng. Xem [hợp đồng API](./API_DOCUMENTATION.md).

| Kết luận Full Restore | Phạm vi đã kiểm tra |
|---|---|
| `PASS` | Đã kiểm tra SHA256, tọa độ, danh mục từng schema và bảng quan trọng, cấu trúc cột và khóa chính, toàn bộ lịch sử Flyway, số dòng và nội dung từng bảng theo bằng chứng của snapshot. |
| `PARTIAL` | Thiếu bằng chứng cùng mốc hoặc kết quả cũ chỉ có tổng số bảng. Với lượt mới, danh mục được đối chiếu từ dump và kiểm tra Flyway thành công nhưng chưa chứng minh dữ liệu gốc trùng khớp. |
| `FAIL` | Lỗi trước hoặc trong khi nạp, thiếu bảng, sai bằng chứng, sai nội dung hoặc chưa kiểm chứng được đích. Xem `failedStep`, `mismatch` và `imported`. Giữ đích để điều tra nếu quá trình thay dữ liệu đã bắt đầu. |

Diễn tập Admin ghi rõ `PITR_REPLAY=NOT_RUN`. Lượt này không kiểm tra chuỗi binlog, không xác nhận tính đúng nghiệp vụ của dữ liệu gốc, quyền truy cập R2 của ảnh, email hay điều kiện mở ghi. Bằng chứng và bản sao cùng kho cần được bảo vệ khỏi sửa đổi. Dùng [DR-02](./RECOVERY_DRILL.md) để xác minh phát lại giao dịch mẫu đến đúng điểm dừng.

## Theo dõi giao dịch chưa lưu và chuẩn bị binlog (giai đoạn 5)

Worker chờ 86.400 giây sau mỗi Full Backup và 60 giây sau mỗi lần quét theo mặc định. MySQL giữ binlog 604.800 giây. Lịch quét chỉ lưu file đã đóng. File đang ghi có thể mở rất lâu khi ít giao dịch. Full Backup, chờ khóa, truyền file và thử lại đều có thể kéo dài thời gian chờ. **Không suy ra giới hạn mất dữ liệu 60 giây.** Chưa chốt RPO nên chưa bật lịch chuyển log tự động. Trước khi thay lịch cần thử với tải đại diện, đo độ trễ và đánh giá dung lượng.

Trong **Admin → Sao lưu → Khôi phục PITR**, xem thời điểm quét, chuyển file, tải lên và giao dịch đã xác minh. Mốc giao dịch lấy từ phần đã commit của binlog, có kiểm tra biên giao dịch và CRC32. File đang ghi chỉ được đọc đến vị trí MySQL công bố.

| Trạng thái | Ý nghĩa và xử lý |
|---|---|
| `IDLE` | Lần quét thành công gần nhất không thấy giao dịch chờ lưu. Có thể có ghi mới sau lần quét. |
| `PENDING` | Tuổi giao dịch chờ lâu nhất tính từ lúc commit. Kiểm tra file đang mở và nhu cầu chuẩn bị binlog. |
| `STALE` | Đã quá hai khoảng chờ kể từ lần quét thành công. Kiểm tra worker, tác vụ đang giữ khóa và R2. |
| `GAP` | Thiếu file, kể cả khi lần quét không báo lỗi. Bảo toàn các bản còn lại trước khi xử lý. |
| `ERROR`, `UNKNOWN` | Lỗi quét hoặc không xác minh được thời gian. Độ trễ chưa xác định. |

Tuổi giao dịch chờ lưu cho biết phần có nguy cơ mất tại lúc quan sát. Để tính mất dữ liệu thực tế cần mốc sự cố đáng tin cậy và mốc giao dịch đã phục hồi được xác nhận. Nếu thiếu, ghi **chưa xác định**.

1. Chỉ khi primary còn hoạt động, chọn **Chuẩn bị binlog** và nhập `BINLOG`. Có thể làm trước khi R2 có file bắt đầu của bản sao. Khi nghi ngờ còn bản duy nhất có nguy cơ hết hạn, giữ bản đó an toàn trước mọi thao tác khởi động lại hoặc chuyển log.
2. Worker giữ khóa, đối chiếu nguồn, tải và xác minh file đã đóng. Nếu thiếu chuỗi, không đo được giao dịch hoặc không đọc lại được file, worker dừng trước khi chuyển. Khi đủ điều kiện mới chạy `FLUSH BINARY LOGS`, rồi quét lại. MySQL có thể dọn log hết hạn khi chuyển file.
3. Đợi đúng tác vụ hoàn tất và kiểm tra lại danh sách. Nếu mất kết nối sau khi chuyển, giữ nguyên file cục bộ để lần quét sau tải lại. Tránh chuyển thêm log để thử kết nối. Không dùng hành động này trong recovery chỉ đọc.

## Khôi phục PITR từ Admin

Chọn đúng bản Full, kiểm tra mốc và tên đích trong hộp xác nhận rồi gõ `KHOI PHUC`. Khi tác vụ xong, chạy lại Compare nếu cần đối soát. Kết quả cũ có thể vẫn còn trên tab So sánh dữ liệu.

Chọn Full Backup và thời điểm đích khi đã có file bắt đầu, trạng thái quét còn mới và đủ mốc xác minh. Giao diện cho yêu cầu từ lúc tạo metadata đến hết giây trước giao dịch đã xác minh gần nhất vì cần một giao dịch sau mốc làm bằng chứng. Giờ tải lên R2 không quyết định giới hạn này. Backend kiểm tra lại tọa độ dump, nguồn, SHA256 và chuỗi giao dịch theo giới hạn 1C. Nếu có nhiều giao dịch cùng giây đích, dùng CLI để chọn vị trí đã xác minh. Restore không tự chuyển log trên primary.

PITR sẽ **xóa và dựng lại** dữ liệu trên `mysql-recovery` của worker. Kiểm tra đích, khóa điều tra và quyền thay dữ liệu trước khi xác nhận. Ô thời gian dùng giờ địa phương của máy chạy trình duyệt rồi chuyển sang UTC. Ví dụ lúc 02 giờ 45 phút 59 giây ngày 27/12/2026 ở UTC+7 tương đương `2026-12-26T19:45:59Z`. Gọi API phải gửi ISO 8601 kèm `Z` hoặc offset. Không gửi giờ thiếu múi giờ. Nếu giờ địa phương lặp lại khi đổi giờ mùa hè, xác minh offset trước khi gửi.

**Ví dụ yêu cầu** `POST /api/admin/backups/restore` qua Gateway với quyền ADMIN và `Content-Type: application/json`. ID và thời gian dưới đây chỉ để minh họa. Phải chọn lại từ bản sao và chuỗi log đã kiểm tra. API nhận thời gian, chỉ CLI 1C nhận trực tiếp vị trí kết thúc giao dịch.

```json
{
  "backupId": "doan1-full-20261226T194557Z",
  "targetTime": "2026-12-27T02:45:59+07:00",
  "target": "recovery",
  "confirmed": true
}
```

**HTTP 202** báo worker đã nhận yêu cầu.

```json
{"jobId":"ee57a366-c445-4b04-a649-685b6199c1bf","status":"RUNNING"}
```

Đọc `GET /api/admin/backups/status` đến khi `operationId` khớp `jobId` và `operationStatus` đã kết thúc. Khi `SUCCEEDED`, đối chiếu `operationResult.backupId`, `targetTime`, `lastCommitUtc`, `recoveryHost` và kiểm tra dữ liệu. Khi `FAILED`, giữ đích và audit, đọc `operationError` và xác định giai đoạn bị ngắt. Nếu mất kết nối hoặc mã đã đổi, tra audit theo mã cũ. Không mặc định thành công hay gửi lại khi chưa rõ kết quả.

**HTTP 409** có thể xuất hiện khi worker bận. Đây là ví dụ rút gọn dùng chung cho Restore và Compare.

```json
{
  "status": 409,
  "code": "CONFLICT",
  "detail": "Đang có tác vụ backup, diễn tập, so sánh hoặc restore khác."
}
```

Yêu cầu bị từ chối, chưa có job mới. Kiểm tra tác vụ đang chạy và khóa điều tra. Không tự gỡ khóa hoặc lặp yêu cầu liên tục. Nếu thiếu xác nhận hoặc mốc không hợp lệ, kiểm tra đầu vào khi nhận HTTP 400.

## So sánh dữ liệu

**Sau mỗi lần diễn tập hoặc PITR, bấm lại So sánh.** Trên phiên bản đã thử, chuyển tab sau khi khôi phục có thể vẫn hiển thị số dòng và chênh lệch của bản recovery trước. Chờ kết quả mới, kiểm tra phạm vi và khi dùng API, đối chiếu `comparedAt` với thời điểm tác vụ khôi phục hoàn tất. Nếu hai mốc mâu thuẫn, kiểm tra lại nguồn và đích trước khi kết luận mất dữ liệu. Xem [ca BKP-037](./BACKUP_HANDOVER.md#kiểm-tra-lại-compare-sau-diễn-tập).

Trong **So sánh dữ liệu**, chọn một trong sáu schema nghiệp vụ. Để trống ô bảng để lấy hợp danh sách bảng ở primary và recovery. Nếu chỉ nhập một số tên, kết quả chỉ áp dụng cho các bảng đó. Khi mất hẳn primary, dùng luồng recovery độc lập. Compare cần kết nối được hai MySQL có UUID khác nhau và quyền đọc trạng thái binlog.

**Ví dụ yêu cầu** `POST /api/admin/backups/compare` với quyền ADMIN. Bỏ trường `tables` để tự dò cả schema.

```json
{"schema":"doan1_catalog","tables":["service_packages"]}
```

**HTTP 200** trả kết quả trực tiếp. Ví dụ rút gọn khi schema có trên cả hai máy nhưng bảng chỉ còn ở recovery. `missingIn` trong phần tử của `tables` chỉ bên thiếu bảng. Trường cùng tên ở cấp ngoài chỉ bên thiếu schema.

```json
{
  "schema": "doan1_catalog",
  "tables": [
    {"name":"service_packages","status":"MISSING_TABLE","missingIn":"PRIMARY","reason":"TABLE_MISSING","truncated":false}
  ],
  "complete": false,
  "reason": "INCOMPLETE",
  "consistency": "FROZEN",
  "requestedTableCount": 1,
  "comparedTableCount": 0,
  "unprocessedTables": ["service_packages"]
}
```

1. Kiểm tra cảnh báo thiếu schema và bảng ở từng phía. `MISSING_TABLE` cho biết bên thiếu, kể cả khi bảng chỉ có ở recovery. `STRUCTURE_DIFFERENT` cho biết siêu dữ liệu khác nhau. Compare kiểm tra engine, collation, thứ tự, tên, kiểu, thuộc tính và mặc định của cột, biểu thức cột sinh cùng thứ tự khóa chính. Chưa kiểm tra toàn bộ chỉ mục phụ, ràng buộc, trigger hoặc lịch sử migration riêng.
2. Bảng tương thích được đọc theo thứ tự byte của từng thành phần khóa chính. Mỗi giá trị được mã hóa theo độ dài và HEX, NULL có dấu riêng. Hai luồng được đối chiếu tuần tự, kể cả sau khi đủ 50 dòng xem trước. `DIFFERENT` chỉ ra khóa thiếu, thừa hoặc cột đổi. Dòng chỉ có ở recovery có thể là ứng viên cần bù. Xác minh mốc thời gian và nghiệp vụ trước khi kết luận dữ liệu bị xóa.
3. Kiểm tra `complete` và `unprocessedTables`. Quá 100 bảng trả HTTP 400. Bảng không có khóa chính, vượt 200.000 dòng ở một trong hai phía, không đọc đủ hoặc không hỗ trợ có trạng thái `SKIPPED`. Hết 60 giây cho cả yêu cầu, hệ thống nêu các bảng đã biết còn chưa xử lý. Nếu hết giờ khi tự dò danh mục, tổng số bảng có thể chưa xác định. Chia nhỏ phạm vi hoặc đối chiếu riêng khi gặp giới hạn.
4. Xem `consistency` trước khi dùng kết quả. `FROZEN` nghĩa là cả hai máy bật `super_read_only` và UUID, cờ cùng tọa độ binlog ổn định ở đầu và cuối lượt đọc. `OBSERVED_STABLE` chỉ cho biết các mốc không đổi. Nếu mốc thay đổi (`SOURCE_CHANGED`) hoặc thiếu bằng chứng (`UNVERIFIED`), kết quả chưa đầy đủ và không xác nhận `SAME`. Kiểm tra tại hai thời điểm không đảm bảo một snapshot chung xuyên suốt. Khi cần quyết định vận hành, chặn ghi và kiểm chứng độc lập theo giai đoạn 2.

`complete=true` cho biết đã kiểm tra đủ phạm vi, vẫn có thể có khác biệt. `truncated=true` chỉ giới hạn phần xem trước, tối đa 50 dòng mỗi nhóm mỗi bảng. Các giá trị được che mặc định, chỉ hiển thị một số ID số nguyên hoặc `BINARY(16)` ở dạng HEX. Email, số điện thoại, khóa nhạy cảm, văn bản và JSON lồng nhau đều được che. Không dùng dữ liệu xem trước để tạo SQL phục hồi. Xem [hợp đồng API](./API_DOCUMENTATION.md).

## Giám sát và cảnh báo (giai đoạn 6)

Prometheus trong Compose đọc `backup-service:8090/actuator/prometheus` mỗi 15 giây trên mạng nội bộ. Không publish cổng 8090. Kiểm tra `up{job="backup-service"}` và trang **Alerts** ngay cả khi trang Admin đã đóng. Xem [9 quy tắc](../docker/prometheus/backup-rules.yml) và [hướng dẫn xử lý từng cảnh báo](./runbooks/backup.md). Chỉ khai báo các quy tắc trong cấu hình mặc định, chưa kết nối đến người nhận bên ngoài.

- Kiểm tra tuổi Full Backup và độ trễ ghi binlog bằng `backup_full_age_seconds`, `backup_binlog_unarchived_age_seconds` và số khoảng thiếu `backup_binlog_missing_ranges`. Giá trị `NaN` báo chưa có số đo. Khi `IDLE`, không có giao dịch chờ tại lần quan sát nên tuổi giao dịch không có giá trị. Chưa đặt ngưỡng RPO cho giao dịch chờ.
- Xem `backup_job_duration_seconds_count` và `backup_job_duration_seconds_bucket` theo `task`, `trigger` sau khi có tác vụ. Thời gian chờ của yêu cầu Admin đang chạy được tính từ lúc tiếp nhận. Dùng `backup_scheduled_running_seconds` cho tác vụ theo lịch.
- Khi dịch vụ vừa khởi động, đợi lần quét mới. Nếu mất trạng thái, kiểm tra lại các bản trên R2. Lỗi gần nhất và thời điểm diễn tập đạt gần nhất vẫn được giữ sau lần thử tiếp theo. Các mốc này được ghi theo UTC.
- Một lượt kiểm tra nội bộ thành công chưa xác nhận đã gửi thông báo. Trước khi bật gửi thật cần chốt người trực, kênh, ngưỡng, thời gian nhắc lại, cách xác nhận và thử thông báo lỗi lẫn phục hồi tới đích được duyệt.

### Thử cảnh báo trong mạng riêng

Dùng JDK 21 trở lên, Python 3, Docker và bản JAR đã đóng gói từ mã hiện tại. Máy cần có các image `doan1-backup-service:latest` của dự án, `prom/prometheus:v2.55.1`, `prom/alertmanager:v0.28.1` và `python:3.12-alpine`. Chạy từ thư mục dự án.

```powershell
mvn.cmd -f back-end/pom.xml -pl backup-service -am package
if ($LASTEXITCODE) { throw 'Đóng gói worker thất bại' }
python scripts/test-backup-monitoring.py
if ($LASTEXITCODE) { throw 'Bài thử cảnh báo chưa đạt' }
```

Bài thử dùng `promtool` kiểm tra cấu hình gốc. Trong mạng Docker tạm, bài thử dùng worker thật với MySQL và R2 không cấu hình sử dụng, ghi trạng thái mẫu vào thư mục tạm rồi dừng worker và dựng lại. Chỉ trong bản cấu hình thử, chu kỳ đọc và đánh giá là 1 giây, thời gian chờ kích hoạt là 4 giây, Prometheus gửi lại sau 2 giây, Alertmanager nhắc lại sau 5 phút. Nơi nhận webhook giả lập kiểm tra `firing`, chống lặp khi vẫn còn khoảng thiếu, và `resolved`. Không dùng bucket, database, khóa hay người nhận thật.

## Khung nhật ký

Theo [DEC-034](./DECISIONS.md#dec-034--websocket-cho-trạng-thái-tác-vụ-và-nhật-ký-admin-backup), trang `/admin/backups` nhận trạng thái tác vụ và nhật ký qua WebSocket `/api/admin/backups/ws`. Mỗi lần kết nối, worker gửi trạng thái hiện tại, tối đa 500 dòng và `lastSeq`. Sau đó worker đẩy từng thay đổi. Dòng lặp được cập nhật theo `seq`. Bộ đệm nằm trong bộ nhớ, mất khi worker khởi động lại và không ghi nội dung dòng dữ liệu.

Khi mất kết nối, giao diện giữ dữ liệu cuối cùng và ngừng báo **Sẵn sàng**. Bấm **Làm mới** để đọc trạng thái, danh sách và nhật ký qua REST một lần. Giao diện tự kết nối lại sau 1, 2, 4, 8, 16 rồi tối đa 30 giây, không polling dự phòng. Nếu phiên hết hạn, làm mới để BFF kiểm tra phiên hoặc đăng nhập lại. Đối chiếu mã tác vụ trước khi thử lại vì mất kết nối không xác nhận tác vụ đã thất bại.

Khi triển khai, cấu hình `BACKUP_WEBSOCKET_ORIGINS` cho `backup-service` bằng danh sách origin của giao diện, phân cách bằng dấu phẩy, gồm giao thức và cổng nếu có. Mặc định là `https://localhost,http://localhost:3000`. Nếu kết nối lỗi, kiểm tra phản hồi `101` qua nginx và Gateway, quyền ADMIN, cookie phiên và origin. Xem [cấu hình Gateway](./services/api-gateway/README.md#websocket-admin-backup).

Thanh điều hướng Admin dùng cùng kết nối. Sau snapshot Backup, khung `adminCounts` mang tổng từng nhóm việc chờ trong `counts`. Nếu nhận `adminCountsUnavailable`, thanh điều hướng giữ số gần nhất và báo mất kết nối với nguồn số liệu. Nếu nhật ký vẫn chạy, kiểm tra `NOTIFICATION_SERVICE_URL` của Backup và [các nguồn của Notification](./services/notification/README.md#số-việc-chờ-admin). Bộ đếm không dùng `seq` của nhật ký.

Đọc thêm trạng thái tác vụ và cảnh báo trên trang Admin, kiểm tra các quy tắc Prometheus riêng. Khung nhật ký không tự gửi email hoặc webhook. Muốn nhận cảnh báo ngoài hệ thống cần cấu hình và kiểm tra tuyến nhận riêng.

## Bảo vệ R2 và dữ liệu tạm (giai đoạn 7)

### Tách kho và khóa

1. Kiểm tra bucket riêng tư đã duyệt, lịch sử nguồn, quyền token và đường truy cập công khai trong Cloudflare. Worker cần `Object Read & Write`, người phục hồi chỉ cần `Object Read only` trong đúng bucket. Cấp token riêng cho kho ảnh. Không cấp quyền quản trị bucket cho worker. Xem [cấu hình token R2](https://developers.cloudflare.com/r2/api/tokens/).
2. Nếu `R2_BUCKET` trùng `PROFILE_IMAGE_PROVIDER_BUCKET` hoặc `PROFILE_IMAGE_CUSTOMER_BUCKET`, worker trả `R2_IMAGE_BUCKET_CONFLICT` trước khi dump, xoay log hoặc ghi R2. Compose chỉ chuyển hai tên kho ảnh cho worker. Khi triển khai ngoài Compose, truyền đúng hai tên này, mặc định là `doan1`. Đường đọc bản cũ vẫn dùng được. Xử lý theo [hướng dẫn bảo mật](./SECURITY.md#kho-backup-và-dữ-liệu-phục-hồi). Đừng đổi tên cấu hình để lách kiểm tra.
3. Nếu thấy `R2_RESTORE_KEY_NOT_SEPARATE`, kiểm tra cặp khóa restore bị thiếu hoặc trùng thành phần với khóa ghi. Admin giữ quy tắc dự phòng của DEC-028. CLI từ chối thiếu khóa đọc hoặc có biến khóa ghi khác rỗng. Phiên đọc của ứng dụng chỉ cho ListObjectsV2, HeadObject và GetObject trong bucket cấu hình. CLI không biết khóa ghi bên ngoài môi trường của nó. Việc đổi tên biến hoặc dùng ID khác không chứng minh token chỉ đọc.
4. Khi thay khóa, cấp cặp mới đúng phạm vi, cập nhật nơi giữ bí mật và tạo lại tiến trình sử dụng khóa đó. Kiểm tra List, Head, Get và đối chiếu SHA256 với mẫu đã biết. Xác minh worker ghi được bản mới trên kho thử. Thu hồi khóa cũ khi các bên đã chuyển xong rồi xác minh khóa cũ bị từ chối. Chỉ lưu thời điểm, vai trò và kết quả kiểm tra. Không ghi ID, secret hay header ký yêu cầu.

### Kiểm tra khóa lưu giữ

| Phạm vi | Cách xử lý |
|---|---|
| `full/`, `binlogs/`, `verification/` | Có thể thử khóa bản nén, binlog đã đóng và bằng chứng snapshot. |
| `metadata/doan1-full-` | Bao gồm metadata JSON và SHA256 của từng bản. |
| `metadata/binlog-manifest.json` | Phải cập nhật được bằng ETag. Không khóa toàn bộ `metadata/` hoặc cả bucket. |

Trên bucket thử riêng có dữ liệu giả, thử hai vòng archive, một Full Backup và diễn tập đọc lại. Kiểm tra manifest tiếp tục đổi, chỉ khóa ghi được tạo object mới, khóa đọc bị từ chối khi tạo hay xóa mẫu riêng. Dùng khóa ghi thử ghi đè và xóa mẫu đã khóa, xác nhận bị từ chối rồi đọc lại và đối chiếu nội dung. Không dùng bản sao đang cần phục hồi làm mẫu. Các điều kiện ghi của SDK bảo vệ khỏi va chạm tên và cập nhật đồng thời. Quy tắc giữ object cần được cấu hình riêng trên Cloudflare. Xem [Bucket Locks](https://developers.cloudflare.com/r2/buckets/bucket-locks/) và [API tương thích S3](https://developers.cloudflare.com/r2/api/s3/api/).

Chỉ bật trên kho thật khi đã xác nhận phạm vi, thời hạn và chi phí. Giữ chuỗi binlog, metadata và bằng chứng đủ lâu cho các bản Full Backup còn cần. Không giả định có thể lấy phiên bản cũ. Repository không tự bật retention, chuyển kho hay xóa object.

### Dữ liệu tạm và bằng chứng

**Kiểm tra volume cũ trước khi nâng cấp.** [Entrypoint](../back-end/backup-service/docker-entrypoint.sh) chỉ đổi chủ sở hữu thư mục trạng thái mặc định và `work/`. Các tệp có sẵn bên trong giữ nguyên quyền. Nếu `status.json` thuộc root và chỉ root đọc được, worker có thể dừng ngay khi khởi động. Xem [kết quả BKP-002](./BACKUP_HANDOVER.md#nâng-cấp-và-sao-lưu-theo-lịch).

1. Khi worker đã dừng, giữ bản sao volume và hồ sơ quyền cũ. Kiểm tra đúng volume, UID/GID người dùng `mysql` của image mới, quyền truy cập thư mục và từng tệp. Giữ nguyên khóa điều tra.
2. Xác minh worker đọc được trạng thái, tạo và thay được tệp trạng thái, ghi nối tiếp audit và lịch sử diễn tập. Nếu cần điều chỉnh quyền, thử trên bản sao và chỉ xử lý từng tệp thường đã xác minh thuộc worker. Không đổi quyền đệ quy hoặc đi theo liên kết tượng trưng.
3. Sau khi khởi động, đối chiếu trạng thái cũ, dòng audit trước và sau, lần quét mới và lỗi archive. Nếu quyền vẫn sai, dừng nâng cấp. Không xóa tệp hoặc khởi tạo volume mới để che lỗi.

- Trong container, worker chạy dưới tài khoản `mysql` với `umask 077`. Thư mục trạng thái, `work/` và thư mục từng tác vụ dùng quyền `0700` khi có POSIX. Dump, bản tải về, binlog, SQL đã giải mã và kết quả lệnh tạm được dọn khi tác vụ kết thúc, kể cả khi lỗi. Nếu worker bị ngắt, lần giữ khóa worker tiếp theo dọn thư mục `work/job-<số>/` có dấu `.backup-worker`. Giữ `recovery-investigation.lock` khi điều tra để tạm ngừng dọn phần sót lại và chặn thay dữ liệu recovery. Không tự dọn file cũ chưa được đánh dấu. Rà soát riêng các bản sót từ trước khi nâng cấp.
- CLI dùng thư mục tạm trong container chạy với `--rm`. Nếu nạp dở, giữ cả volume đích và `recovery-audit`. Bảo vệ báo cáo, kế hoạch và bản lưu trạng thái bên ngoài Git theo thời hạn điều tra được phê duyệt. Giới hạn quyền đọc cả với ID kỹ thuật, tên bảng, số dòng và hash. Không sao chép log cũ chưa rà soát vào báo cáo.
- Mất `backup-worker-state` vẫn có thể liệt kê Full Backup và binlog bằng khóa đọc. R2 không tái tạo `status.json`, `audit.jsonl`, `drill-history.jsonl` hay khóa điều tra. Sao lưu riêng các tệp này ở nơi được bảo vệ. Trước khi chạy lại hãy kiểm tra tình trạng điều tra và khóa đích, đợi quét mới, rồi diễn tập lại nếu thiếu bằng chứng.
- `R2StorageTests` chạy SDK S3 với kho giả lập trong bộ nhớ, dữ liệu tổng hợp và MySQL mô phỏng. `BackupWorkspaceTests` kiểm tra quyền POSIX và dọn file. Các bài này không xác nhận quyền token, khả năng đọc công khai, retention hay chi phí trên Cloudflare thật.
