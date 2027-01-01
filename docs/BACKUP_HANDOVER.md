# Bàn giao hệ thống backup

**BKP-002 và BKP-037 đã đạt khi kiểm tra lại ngày 30/12/2026 trên môi trường cách ly.** Các mục ngày 28/12 giữ kết quả ban đầu trên bản làm việc dựa trên `2efe126`. Đã xác minh đường sao lưu và khôi phục bằng dữ liệu mẫu trên R2 thật. Vẫn cần tách quyền và xác nhận mục tiêu vận hành trước khi triển khai.

## Kết quả R2 thật ngày 30/12/2026

[BKP-003](./VERIFICATION_53_2026-12-30.html#BKP-003) và [BKP-005](./VERIFICATION_53_2026-12-30.html#BKP-005) đạt. Dự án Compose `qa3-a1a177539ad74a9f` dùng Gateway, worker Java, hai MySQL 8.0.46 có UUID khác nhau và volume mới. Dữ liệu mẫu là bảng `qa_pitr` trong sáu schema Identity, Profile, Catalog, Booking, Notification và Review. Không gắn volume của hai máy chủ gốc.

| Bước | Kết quả quan sát |
|---|---|
| Cô lập R2 | SDK gửi yêu cầu thật đến Cloudflare. Bộ thử giới hạn khóa và danh sách object trong `qa-integration/qa3-a1a177539ad74a9f/`, tách khỏi lịch sử nguồn hiện có. Bộ lọc này chỉ áp dụng cho bài thử. |
| Lịch sao lưu | Worker tự tạo `doan1-full-20261230T150343Z` (1086 byte nén). Đã đối chiếu API, trạng thái trên đĩa và audit. Health UP, `lastFullBackupError` và `lastBinlogArchiveError` trống. |
| Chuỗi binlog | Bốn tệp `doan1-bin.000001` đến `doan1-bin.000004` có SHA-256 khớp. Không thiếu khoảng nào. Lệnh chuyển binlog chỉ chạy trên nguồn mẫu. |
| Khôi phục | Gateway nhận POST xác nhận đích recovery, trả 202. Trạng thái cuối SUCCEEDED. Mốc `2026-12-30T15:06:34Z`, giao dịch cuối đã phát lại `2026-12-30T15:06:31.451279Z` trong `doan1-bin.000004`. |
| Đối chiếu | Mỗi schema có dòng `base` ở bản Full, thêm `keep` trước mốc rồi `exclude` sau mốc. Recovery có đúng hai dòng đầu trong cả sáu bảng. Nguồn giữ cả ba dòng mỗi bảng, tổng 18. |
| Dọn môi trường | Hai lần liệt kê sau dọn trả 0 object thử. Đã gỡ bốn container và ba volume của bài thử. ID, điểm gắn, trạng thái dừng và thời điểm dừng của hai MySQL ban đầu không đổi. |

Lần chạy đầu, lớp giới hạn đường dẫn của bộ thử thiếu thư mục `verification/` và cấu hình đọc thay thế bộ lọc. Đã sửa bộ thử để giữ cả quyền chỉ đọc của ứng dụng lẫn giới hạn tiền tố. Gateway dùng bản JAR cố định để tránh gián đoạn khi Maven dựng lại. Đích thử đặt nhầm `server_id=12` nên worker từ chối trước khi nhập. Sau khi sửa cấu hình thử về 2 và đối chiếu lại UUID, PITR thành công. Không thay đổi điều kiện bảo vệ đích.

Mã lỗi của lần từ chối trước đây bị rút gọn thành `BACKUP_FAILED`. Kiểm thử `BackupStateStoreTests` xác nhận bản sửa giữ `RECOVERY_NOT_AVAILABLE` và tiếp tục ẩn nội dung chi tiết. Khi gặp mã này, kiểm tra khóa `doan1_recovery`, `server_id=2` và `read_only=0` trên đúng máy đích trước khi thao tác.

**Giới hạn** · Dùng Cloudflare R2 thật với dữ liệu mẫu trong tiền tố thử riêng. Khóa đọc khôi phục vẫn trùng khóa ghi. Chưa chứng minh phân quyền chỉ đọc độc lập tại Cloudflare. Chưa thử khôi phục dữ liệu người dùng hoặc chuyển ứng dụng sang máy đích. Biên bản cục bộ nằm trong `target/qa3-a1a177539ad74a9f/` gồm `bkp003.json`, `plan.json`, `bkp005.json`, `after.txt` và `closed.json`.

## Kiểm tra bổ sung Full và PITR ngày 30/12/2026

Lệnh `pwsh -NoProfile -File scripts/test-r2-recovery.ps1 -Fixture -CoreOnly -Operator qa53` đạt DR-01 và DR-02 trên MySQL tạm. Biên bản cục bộ nằm tại `target/recovery-drills/doan1-dr-d-47431ff674d4/report.json`. Kho HTTPS mô phỏng chỉ phục vụ kiểm tra CLI. [BKP-003 và BKP-005](./VERIFICATION_53_2026-12-30.html#BKP-003) được xác nhận bằng lượt R2 riêng ở trên.

## Kiểm tra lại ngày 30/12/2026

Lượt `doan1-check-bc57462850f6` dùng JAR từ Maven verify, entrypoint đã sửa, hai MySQL 8.0.46 mới trong mạng Docker nội bộ và kho S3 mô phỏng qua HTTPS. Không dùng volume, tài khoản hoặc dữ liệu MySQL của ứng dụng. Đã dừng các container và dọn mạng thử.

| Ca | Thiết lập và bằng chứng | Kết quả |
|---|---|---|
| BKP-002 | `status.json` và `audit.jsonl` thuộc `root:root`, quyền `0600`. Trước sửa, tiến trình `mysql` không đọc được trạng thái. Sau sửa, hai tệp thuộc `mysql:mysql`, quyền `0600`. Dấu `legacyMarker=v1` và dòng audit đầu tiên còn nguyên. Worker ghi nối tiếp audit, giữ `work/previous.txt` với nội dung và quyền cũ, sao lưu Full và lưu binlog theo lịch. | **PASS**. `missingBinlogs` trống. |
| BKP-037 | SQL và API Compare đều ghi nhận `doan1_catalog.package_history` có 1 dòng ở primary và 52 ở recovery. Sau Full Restore, worker xác minh nội dung 13 bảng trong 6 schema. SQL và API đều trả 1 và 1. | **PASS**. Chromium dùng lại hai phản hồi Compare, xác nhận giao diện xóa bảng cũ trước khi bấm So sánh và hiển thị 1 và 1 sau khi bấm. |

Bằng chứng cục bộ trong `target/recovery-drills/doan1-check-bc57462850f6/` gồm `report.json`, `compare-before.json`, `compare-after.json` và `ui.json`. Trình duyệt chạy riêng với phiên Admin và trạng thái tác vụ mô phỏng. Vitest còn kiểm tra PITR thất bại và khi phát hiện Full hoặc PITR từ phiên khác. Lượt này không chạy PITR thật. Giữ nguyên kết quả BKP-003 và BKP-005 cho đến khi thử trên Cloudflare R2.

### Chạy lại kiểm thử quyền tệp

Từ thư mục gốc, dùng PowerShell và image `doan1-backup-service:latest` có sẵn. Lệnh chạy [kịch bản kiểm tra](../scripts/test-backup-state.sh) trên hệ thống tệp tạm. Tiến trình thử thay Java để kiểm tra quyền sau khi hạ quyền, hai lần khởi động, khóa điều tra, chế độ recovery và việc từ chối liên kết tượng trưng hoặc liên kết cứng.

```powershell
$entry = (Resolve-Path -LiteralPath back-end/backup-service/docker-entrypoint.sh).Path
$probe = (Resolve-Path -LiteralPath scripts/test-backup-state.sh).Path
docker run --rm --network none --tmpfs /var/lib/backup-worker --tmpfs /var/lib/mysql --mount "type=bind,source=$entry,target=/test-entrypoint.sh,readonly" --mount "type=bind,source=$probe,target=/probe.sh,readonly" --entrypoint bash doan1-backup-service:latest /probe.sh
```

## Việc cần xử lý trước khi vận hành

| Người phụ trách | Việc cần làm | Bằng chứng để đóng việc |
|---|---|---|
| Quản trị R2 | Compose chọn `backup` cho Full Backup và binlog, `doan1` cho ảnh. Giữ nguyên bản cũ. Xác minh `backup` là kho riêng tư, trống hoặc cùng lịch sử nguồn. Khóa ghi vẫn trùng khóa ảnh. Cấp khóa ghi riêng cho backup và xác minh khóa restore chỉ đọc được kho này. | Xác nhận quyền, truy cập công khai, endpoint, điều kiện ghi và chính sách giữ object tại nhà cung cấp. Đối chiếu trạng thái worker sau khi đổi. Không ghi giá trị khóa vào hồ sơ. |
| Người vận hành và người kiểm tra độc lập | Thử Full và PITR trên bucket thử riêng ở R2 theo [hướng dẫn](./RECOVERY_DRILL.md#điều-kiện-còn-phải-kiểm-chứng-trên-r2). Kiểm tra lại từ máy sạch, kể cả khi mất trạng thái worker. | Danh sách bản sao, SHA256, audit đọc, UUID, tọa độ, dữ liệu trước và sau điểm dừng, thời gian thực đo và xác nhận của người thứ hai. |
| Vận hành và chủ dịch vụ | Duyệt mức mất dữ liệu chấp nhận được (RPO), thời gian mở lại dịch vụ (RTO), lịch Full, chuyển log, thời hạn giữ và người nhận cảnh báo ngoài máy chính. | Quyết định đã ghi nhận, phép đo với dung lượng đại diện, xác nhận nhận và kết thúc cảnh báo qua kênh đã duyệt. |
| Điều phối sự cố | Trước mỗi lần chuyển máy, áp dụng [quy trình theo sự cố](./BACKUP_RECOVERY.md#chọn-quy-trình-theo-sự-cố). | Bằng chứng chặn ghi, phần dữ liệu cần bù hoặc mất được duyệt, kết quả thử quay lại, kiểm tra hàng đợi và xác nhận chỉ có một nguồn ghi. |

Hai lượt chạy mô phỏng trước đây chưa đo RPO hoặc RTO thực tế. Lượt R2 thật ngày 30/12 xác nhận BKP-003 và BKP-005 riêng với dữ liệu mẫu.

## Kiểm thử thủ công ngày 28/12/2026

Project `doan1-manual-184981fb3a` chạy Gateway, Identity, worker Java từ mã hiện tại, MySQL 8.0.46 nguồn và recovery riêng, giao diện Next.js cục bộ và Mailpit. Kho HTTPS mô phỏng các thao tác S3 trên object nhỏ trong bộ nhớ. Không kiểm tra chữ ký, quyền token, multipart hoặc độ bền trên Cloudflare. Lần đầu đăng ký trả 503 khi chưa có SMTP. Các kết quả về email dưới đây ghi nhận sau khi thêm Mailpit và khởi động lại Gateway. Profile và Catalog API không chạy trong mô hình này nên các lỗi tải danh mục và hồ sơ ngoài trang Backup không được tính là kiểm thử toàn hệ thống.

### Nâng cấp và sao lưu theo lịch

- **BKP-002 · FAIL.** Trên bản sao volume có `status.json`, `audit.jsonl`, `work/previous.txt` thuộc `root:root` với quyền `0600`, worker thoát mã 1. Nguyên nhân đầu tiên là `status.json (Permission denied)` khi khởi tạo `BackupStateStore`. Hai thư mục đã chuyển sang `mysql:mysql` và `0700`. Cả ba tệp vẫn thuộc root. Chưa kiểm chứng được lỗi ghi audit độc lập trong lượt này.
- **BKP-029 · PASS sau can thiệp trên mẫu.** Đổi chủ sở hữu đúng hai tệp trạng thái và audit rồi khởi động lại. Dấu `legacyProbe=v1` và dòng audit cũ còn nguyên, SHA256 của tệp trong work không đổi. Lượt quét lưu được ba binlog đầu, `missingBinlogs=[]`. Full theo lịch tạo `doan1-full-20261228T015001Z` gồm sáu schema, 5.665 byte, tại `doan1-bin.000004:157`. SHA256 của bản nén là `c46665ee90773d350ded66a385bb1ae514fd3132e29e20fdcfc623c198c9a564`. Can thiệp này chỉ áp dụng trên volume thử. Xem [lưu ý nâng cấp](./BACKUP_RECOVERY.md#dữ-liệu-tạm-và-bằng-chứng).

### Gateway, Admin và MySQL

| Ca | Thao tác và bằng chứng |
|---|---|
| MAIL-001 | Đăng ký CUSTOMER, nhận mã xác minh và liên kết đặt lại trong Mailpit. Đặt lại trả 200, dùng lại liên kết trả 400, mật khẩu cũ trả 401 và mật khẩu mới đăng nhập được. |
| BKP-030 | Đọc status, danh sách Full, binlogs, logs và drill/latest qua Gateway. Cả năm đường dẫn lần lượt trả 401 khi chưa đăng nhập, 403 cho CUSTOMER và 200 cho ADMIN. Status và logs có `no-store`. Thiếu xác nhận Restore, Drill hoặc Prepare, yêu cầu ghi primary, giờ thiếu offset và `after=-1` đều trả 400. Compare với schema hệ thống trả 404. |
| BKP-031 | Trên trình duyệt chọn Full mới nhất, kiểm tra nút bị khóa trước khi nhập `DIEN TAP`. Mã tác vụ `8d7b5718-b598-4435-9b6e-6874026cc32a`, mã kết quả `07c34792-d111-4186-a4b5-855206dc10bb`. Giao diện và API báo `FULL_RESTORE=PASS`, `PITR_REPLAY=NOT_RUN` và `SNAPSHOT_CONTENT`. MySQL có 29 bảng thuộc sáu schema. |
| MAN-002 | Trên Catalog V3 vừa phục hồi, chạy Flyway V4 và validate cả bốn migration. Một gói cũ có `archived_at=NULL`. SHA256 của dữ liệu các cột cũ và danh sách ràng buộc trước và sau cùng bằng `caf7d21a761743dba8c01eac5e7780feb940a6cf0262caacf8918079801a3669`. Nguồn vẫn V3. Kết quả chỉ áp dụng cho Catalog trên dữ liệu mẫu. |
| BKP-032 | Trên nguồn mẫu, đổi giá gói từ 150.000 thành 175.000 rồi xóa dòng bằng SQL để mô phỏng sự cố. Cả hai giao dịch nằm trong binlog 000004. Prepare trả 202, sau đó `SUCCEEDED`. Gọi PITR qua Gateway với `2026-12-28T08:54:58+07:00`. Tác vụ `9d2ce35b-e72a-4534-8624-403f886e3ba2` trả 202 rồi `SUCCEEDED`. Compare chạy đồng thời trả 409 `CONFLICT`. Giao dịch cuối là `01:54:58.680146Z`. Recovery có đúng một gói giá 175.000, phiên bản 1. Nguồn vẫn không có dòng này, UUID và tọa độ `doan1-bin.000005:157` không đổi trước và sau PITR. |
| BKP-033 | Khi đích V4 và nguồn V3, Compare báo `STRUCTURE_DIFFERENT`, `complete=false`. Sau PITR hai bên cùng V3, API báo `DIFFERENT`, `complete=true`, `missingCount=1`. Giao diện hiển thị 0 dòng ở nguồn, 1 ở recovery, che nội dung và cảnh báo hai bên chưa khóa ghi. |
| BKP-034 | Trên giao diện, chọn cùng bản Full và nhập 08:54:57 GMT+7 ngày 28/12/2026. Nút chỉ bật sau khi nhập `KHOI PHUC`. Mã `2b25a849-5274-4367-b6ea-c7bb5c5d7ebe` báo hoàn tất. `lastRestore.targetTime` lưu `2026-12-28T01:54:57.000Z` và `lastCommitUtc` là `01:54:40.667110Z`. Ca này kiểm tra chuyển giờ và kết quả tác vụ. Đích tạm đã mất sau khi Docker dừng nên chưa truy vấn lại giá tại mốc này. |

### Kiểm tra lại Compare sau diễn tập

Sau khi Docker khởi động lại, tạo bản Full mẫu mới `doan1-full-20261228T065532Z` và nạp vào đích trống mới. Các bước dưới đây chỉ áp dụng cho đích thử được phép thay dữ liệu.

1. **BKP-035 · PASS.** Bảng `doan1_catalog.package_history` có một dòng mỗi bên. Thêm 51 dòng mẫu riêng trên recovery. So sánh từ Admin và Gateway đều ghi 1 dòng ở nguồn, 52 ở recovery, thiếu 51 dòng tại nguồn. Phản hồi có `complete=true`, `truncated=true` và 50 dòng xem trước đã che. UI nêu rõ giới hạn 50.
2. **BKP-036 · PASS.** Tạo dấu giữ đích trên volume mẫu. Yêu cầu diễn tập và PITR có xác nhận đều trả 409 `CONFLICT`. Đích còn 52 dòng. Gỡ đúng dấu do lần thử này tạo.
3. **BKP-037 · FAIL.** Chạy lại Compare, chuyển sang Diễn tập và nạp Full nêu trên. Tác vụ `088815d9-531e-4f70-88c3-b68e2b180258` báo PASS, xác minh 29 bảng. Quay lại tab So sánh dữ liệu vẫn thấy 1 và 52, thiếu 51 dòng, không có dấu hiệu kết quả đã cũ. Bấm So sánh lại cho 1 và 1. Truy vấn `SELECT COUNT(*) FROM doan1_catalog.package_history` trên từng máy đều trả 1 và API xác nhận `SAME`. [Mã giao diện](../front-end/src/features/admin/view-model/use-backups.ts) xóa kết quả khi chạy Compare hoặc đổi phạm vi, chưa xóa sau diễn tập. Trước khi xử lý chênh lệch phải so sánh lại.
4. **BKP-038 · PASS.** Trong một worker riêng, tắt mạng, không gắn volume MySQL, đặt tên kho ảnh trùng tên kho backup và dùng chung cặp khóa giả. Full và archive theo lịch cùng báo `R2_IMAGE_BUCKET_CONFLICT`. Trạng thái trả cả mã đó và `R2_RESTORE_KEY_NOT_SEPARATE`. Đây là kiểm tra chặn ghi cục bộ.

## Kết quả đối chiếu với test tự động

Lượt thủ công có 11 ca đạt và 2 ca thất bại trong 13 ca đã chạy (MAN-002, MAIL-001, BKP-002 và BKP-029 đến BKP-038). Hai ca yêu cầu R2 thật được theo dõi riêng. Đã chạy lại các lệnh sau trên cùng bản làm việc.

| Lệnh | Kết quả |
|---|---|
| `mvn.cmd -o -f back-end/pom.xml -pl backup-service,api-gateway,identity-service,catalog-service -am test --no-transfer-progress` | 253/253, không bỏ qua. Backup 150, Gateway 21, Identity 31, Catalog 21 và Common 30. |
| `npm.cmd --prefix front-end test -- src/features/admin/view/backups/backups-page.test.tsx --reporter=dot` | 25/25. |

Ngày 28/12, cả hai bộ test đều đạt dù BKP-002 và BKP-037 vẫn tái hiện được. [Lượt ngày 30/12](#kiểm-tra-lại-ngày-30122026) đã bổ sung đúng các trường hợp này.

## Biên bản kiểm thử tự động giai đoạn 9

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| Backend | PASS 212, không bỏ qua | Backup 150, Catalog 21, Booking 11, Common 30. Báo cáo Surefire tại `back-end/<module>/target/surefire-reports/`. |
| Frontend | PASS 168 trong 33 file | Vitest gồm Admin Backup. Typecheck và ESLint đều trả mã 0. |
| Compose recovery | PASS 3 cấu hình | CHECK, FULL_ONLY và PITR qua `config -q` với biến mẫu. Đối chiếu cấu hình đã ghép, mạng DB nội bộ, không mở cổng, không cấp khóa ghi, hai chế độ nạp dùng tài khoản import và volume audit. |
| DR-01 đến DR-07 | PASS 7/7 | `doan1-dr-d-42b4e2cb4310` dùng kho HTTPS mô phỏng S3. Cả 5 đích mới chỉ ghi nhận HEAD và GET, không có yêu cầu ngoài dự kiến. DR-05 chặn phiên tranh khóa. DR-06 nhận diện nạp dở, từ chối dùng lại đích. Đã dừng 5 project, giữ volume DB và audit. |
| DR-08 đến DR-13 | PASS 6/6 | `doan1-dr2-623b8d4bdec8` chạy MySQL và RabbitMQ riêng, mô phỏng ứng dụng. Chặn 4 lần ghi thử, từ chối sai UUID và thiếu phê duyệt, giữ 4 lịch hẹn sau khi dựng lại, dọn xong môi trường thử. |
| Xuất và nạp lại | PASS | `doan1-dr-transfer-7cb298bef425`, PowerShell 7.7.0, MySQL 8.0.46. Kiểm tra quyền từ script 002, đủ 12 dòng trên 6 schema, đúng tiếng Việt và byte nhị phân. Chặn sai UUID, sai hash và đích không trống. Đã dọn hai container mẫu. |
| Giám sát | PASS trên mạng thử | `promtool` nhận 9 quy tắc. Worker và bộ nhận webhook cục bộ kiểm tra cảnh báo phát sinh, chống gửi lặp khi thiếu binlog và kết thúc cảnh báo khi hồi phục. |
| Tài liệu | PASS kiểm tra tĩnh | Đọc được 5 mẫu JSON, phân tích cú pháp 17 đoạn PowerShell, kiểm tra 44 liên kết nội bộ và đối chiếu 6 schema trong 8 tệp. Không chạy các lệnh chuyển máy thật. |

Ba mã lần chạy ở trên tương ứng với `target/recovery-drills/<mã>/report.json` trên máy thử. Bản dump mẫu 8.175 byte có tọa độ `doan1-bin.000003:4233`, SHA256 ở nguồn, host và đích đều là `ae196773ef53277b367c28a0579bc11c73cfdb417e4c5b69d938102fff92be1f`. Hash này chỉ dùng đối chiếu lần chạy đã ghi. Mỗi lần chạy mới có UUID, tọa độ và hash riêng. Không lưu dump hoặc báo cáo thô vào Git.

## Chạy lại từ thư mục gốc

Chuẩn bị trước các image, JDK, công cụ và thư viện theo [hướng dẫn diễn tập](./RECOVERY_DRILL.md) và [thử cảnh báo](./BACKUP_RECOVERY.md#thử-cảnh-báo-trong-mạng-riêng). Maven dùng cache cục bộ với `-o`. Chỉ chạy lệnh đóng gói bỏ qua test sau khi bộ backend tương ứng đã đạt trên cùng mã nguồn.

```powershell
mvn.cmd -o -f back-end/pom.xml -pl backup-service,catalog-service,booking-service -am test --no-transfer-progress
if ($LASTEXITCODE) { throw 'Backend chưa đạt' }
npm.cmd --prefix front-end test -- --maxWorkers=2 --reporter=dot
if ($LASTEXITCODE) { throw 'Frontend chưa đạt' }
npm.cmd --prefix front-end run typecheck
if ($LASTEXITCODE) { throw 'TypeScript chưa đạt' }
npm.cmd --prefix front-end run lint
if ($LASTEXITCODE) { throw 'Lint chưa đạt' }
pwsh -NoProfile -File ./scripts/test-backup-handoff.ps1 -Fixture
if ($LASTEXITCODE) { throw 'Xuất và nạp lại chưa đạt' }
pwsh -NoProfile -File ./scripts/test-r2-recovery.ps1 -Fixture -Operator operator01
if ($LASTEXITCODE) { throw 'DR-01 đến DR-07 chưa đạt' }
python scripts/test-recovery-cutover.py --fixture
if ($LASTEXITCODE) { throw 'DR-08 đến DR-13 chưa đạt' }
mvn.cmd -o -f back-end/pom.xml -pl backup-service -am package -DskipTests --no-transfer-progress
if ($LASTEXITCODE) { throw 'Đóng gói worker thất bại' }
python scripts/test-backup-monitoring.py
if ($LASTEXITCODE) { throw 'Giám sát chưa đạt' }
```

Thay `operator01` bằng mã người chạy khi ghi nhận lượt mới. Để kiểm tra riêng Compose, chọn lần lượt ba chế độ ở bước 1 của [quy trình CLI](./BACKUP_RECOVERY.md#khi-mất-hoàn-toàn-mysql-chính--recovery-độc-lập-1a1c) với biến mẫu và dừng sau `config -q`. Không đưa đầu ra cấu hình chứa bí mật vào nhật ký.

## Lịch đề xuất để duyệt

| Tần suất | Kiểm tra và lưu bằng chứng |
|---|---|
| Hằng ngày | Xem [cảnh báo và cách xử lý](./runbooks/backup.md), trạng thái worker, lần quét mới, tuổi Full, giao dịch chưa lưu, khoảng thiếu binlog, lỗi R2 và dung lượng tạm. Ghi mốc UTC và người xử lý nếu thiếu số đo hoặc có cảnh báo. |
| Hằng tuần | Diễn tập Full trên đích được phép thay dữ liệu. Đối chiếu SHA256, tọa độ, cấu trúc, số dòng và nội dung theo snapshot. Ghi nhận `PARTIAL` và các bảng chưa kiểm tra. Full đạt chưa xác nhận PITR. |
| Hằng tháng | Diễn tập PITR, kiểm tra giao dịch tốt cuối, giao dịch bị loại và giao dịch hợp lệ cần bù. Đo thời gian tải, nạp, phát lại và đối soát. |
| Hằng quý và sau thay đổi lớn | Dựng từ máy sạch, giả định mất primary, khóa ghi, trạng thái worker và đường Admin. Thử DR-01 đến DR-13, luân phiên người thao tác và người xác nhận. Thử cả kênh cảnh báo độc lập khi được phê duyệt. |

Đây là lịch đề xuất, chưa bật thêm tác vụ tự động. Bàn giao bộ Compose và image đúng phiên bản, hướng dẫn, vị trí lấy bí mật, danh sách liên hệ, bằng chứng và bản sao audit ngoài máy chính cho người được ủy quyền. Ghi ngày, người thực hiện, người xác nhận, kết quả từng mục và việc còn mở. Chỉ ghi PASS cho phạm vi đã kiểm chứng.
