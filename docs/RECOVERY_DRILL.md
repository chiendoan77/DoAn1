# Diễn tập phục hồi và thay MySQL

## Xuất và nạp lại bản sao bằng PowerShell

Chạy từ gốc kho bằng PowerShell 7.3 trở lên, Docker Compose v2 và image cục bộ `mysql:8.0.46`. [Script thử](../scripts/test-backup-handoff.ps1) chỉ nhận chế độ dữ liệu mẫu. [Hai máy MySQL](../scripts/recovery-drill/handoff.yml) dùng thư mục dữ liệu trong RAM, không có mạng, không dùng `.env`, R2 hay volume ứng dụng. Mỗi lần chạy tạo project và mật khẩu mới. Không dùng bài thử này để nạp dump thật.

```powershell
pwsh -NoProfile -File ./scripts/test-backup-handoff.ps1 -Fixture
if ($LASTEXITCODE) { throw 'Chưa nghiệm thu được đường xuất và nạp lại' }
```

1. Script chạy init 001 và 002 rồi đọc `SHOW GRANTS`. Tạo hai dòng cho mỗi schema, khóa nguồn và kiểm tra UUID, cờ chỉ đọc cùng tọa độ trước và sau dump.
2. Lệnh `docker compose exec -T` truyền tên biến `MYSQL_PWD` cho tiến trình. Dump dùng `--hex-blob` và `--result-file`. Script chép file bằng `docker cp`, so SHA256 ở nguồn, host và đích, đọc riêng để kiểm tra UTF-8, kết thúc dump và tọa độ.
3. Đích phải có đúng ID container, hostname, UUID độc lập, server ID 62 của bộ mẫu và chưa có schema nghiệp vụ. Script thử sai UUID và sai hash trước khi cho phép nạp. Trong container đích, shell xác nhận không có TTY rồi chuyển file trực tiếp cho `mysql --binary-mode --default-character-set=utf8mb4`. Mã thoát khác 0 làm bài thử thất bại.
4. Script kiểm tra lại điều kiện từ chối nạp chồng, so số dòng và HEX của từng cột mẫu ở cả hai phía, gồm `Tiếng Việt – Đặng Thị Ánh 🧪` và chuỗi byte `00FF0D0A1A5C2780FE`. So sánh áp dụng cho bảng mẫu, chưa chứng minh dữ liệu nghiệp vụ thật.

Chỉ ghi PASS khi mã thoát là 0, `target/recovery-drills/<project>/report.json` có `status=PASS`, `cleaned=true`, đủ 6 schema × 2 dòng và các kiểm tra quyền, nội dung, từ chối đều đạt. Giữ báo cáo và dump mẫu cùng nhau để kiểm tra lại hash. Khi lỗi, giữ bằng chứng và xem thông báo đầu tiên. Nếu chưa dọn xong, xác minh đúng project `doan1-dr-transfer-<id>` trước khi xử lý. Tạo project mới bằng cách chạy lại script. Xem [biên bản bàn giao](./BACKUP_HANDOVER.md).

## Chặn ghi, chuyển máy và quay lại (giai đoạn 2)

Chạy từ thư mục gốc bằng Python 3 có thư viện chuẩn, Docker đang hoạt động và hai image cục bộ `mysql:8.0.46`, `rabbitmq:3.13.7-management-alpine`. Đã thử với Python 3.13.5. Không cần chạy bộ 1D trước.

```powershell
python scripts/test-recovery-cutover.py --fixture
if ($LASTEXITCODE) { throw 'Diễn tập chuyển máy chưa đạt' }
```

Script không nhận địa chỉ DB, không đọc `.env` hoặc gọi R2. Mỗi lần chạy tạo mạng Docker nội bộ `doan1-dr2-<id>`, MySQL và RabbitMQ riêng với dữ liệu tạm trong RAM. Chỉ HTTP mẫu lắng nghe ngắn hạn trên cổng ngẫu nhiên của 127.0.0.1. Script dùng hai file khởi tạo schema và quyền dịch vụ trong `docker/mysql/init`. Nó dừng container theo ID đã tạo, sau đó gỡ mạng của lần thử. Nếu bị ngắt, đối chiếu tên và ID của chính lượt đó trước khi xử lý tài nguyên còn sót.

| Ca | Điều kiện đạt trên mô hình |
|---|---|
| DR-08 | Quan sát được job đang ghi, HTTP trả 503 khi chặn, job hoàn tất. MySQL từ chối job, publisher, consumer và client quản trị ghi trực tiếp. Ba lần đo không có giao dịch ghi, binlog đứng yên và sự kiện chờ vẫn còn trên RabbitMQ. |
| DR-09 | Lưu binlog trước khi xoay, kiểm tra dung lượng, SHA256, tọa độ dump và UTF-8. Nạp lại sáu schema trên máy trống khác, kiểm tra tài khoản, quyền, tên bảng và toàn bộ dòng mẫu. |
| DR-10 | Bù đúng một review trên bản sao. Giữ cả ba booking kể cả hai giao dịch sau khi xóa. Xác minh các liên kết và hash của tài sản mẫu. |
| DR-11 | Sai UUID hoặc thiếu phê duyệt đều chặn mở ghi. Khi chưa ghi mới, chuyển về nguồn cũ chỉ đọc, xác nhận trạng thái trước thay đổi. |
| DR-12 | Đọc thử rồi mở ghi một máy, từ chối mở máy thứ hai. Ghi booking thứ tư. Xử lý sự kiện tồn, gửi trùng một lần, kiểm tra bốn thông báo, bốn email mô phỏng và hàng đợi trống. |
| DR-13 | Chặn quay lại trực tiếp sau ghi. Lưu bản sau chuyển và chênh lệch. Gỡ máy nguồn mẫu, dựng máy thứ ba từ bản chuẩn và bù phần đã đối chiếu. Kiểm tra bản full mới, giao dịch sau snapshot, file log đã xoay và hash các bản cũ. |

Đọc `target/recovery-drills/<mã lượt>/report.json`. Chỉ công nhận khi mã thoát 0, đủ sáu ca và `cleaned=true`. Các thư mục theo UUID tách riêng bản trước thay đổi, bản chuẩn, bản sau ghi và chuỗi mới. Tọa độ, số byte và SHA256 trong báo cáo dùng để đối chiếu các tệp mẫu lưu tại máy. Tệp binlog hiện hành được giữ theo vị trí lúc chụp. Bản archive sau khi xoay nằm riêng trong `binlogs`.

**Phạm vi.** Đây là mô hình điều phối. HTTP, job, outbox, consumer, chuyển tuyến và quyết định phê duyệt do script mô phỏng. RabbitMQ dùng API quản lý trên hàng đợi độc lập với một consumer. Email và ảnh dùng bộ đếm và tệp mẫu. Lịch sử Flyway cùng các bảng nghiệp vụ là dữ liệu tổng hợp. Phần bù chỉ áp dụng cho đúng chênh lệch mẫu đã kiểm tra. Chưa chạy ứng dụng Spring, Flyway validate, worker tải lên R2 hoặc thử sự cố giữa gửi email và ghi nhận kết quả. Thời gian chạy không đại diện cho thời gian phục hồi thực tế. Khi thao tác thật, tuân theo [quy trình chuyển máy](./BACKUP_RECOVERY.md).

## Mất hoàn toàn MySQL chính (1D)

Mục tiêu là phục hồi sáu schema trên MySQL 8.0.46 trống sau khi máy mẫu đã biến mất. Dùng [quy trình recovery độc lập](./BACKUP_RECOVERY.md) cho sự cố thật. Bài thử dưới đây chỉ dùng dữ liệu tổng hợp và kho HTTPS mô phỏng một phần API S3. Không cần kết nối tới Cloudflare, tài khoản ứng dụng hay bản sao của dự án đang chạy.

### Chạy lại từ đầu

1. Dùng bản mã nguồn có cả ba file `docker/recovery/compose*.yml` và thư mục `scripts/recovery-drill`. Mở PowerShell 7.3 trở lên tại thư mục gốc. Cần JDK 21 trở lên có `javac` và `keytool`, Docker chạy Linux containers và Compose v2 có `--wait`. Docker phải đọc được thư mục dự án. Lần dựng image đầu có thể cần tải image và phụ thuộc. Dành chỗ cho năm bộ volume MySQL và audit, kể cả khi các container đã dừng.
2. Chọn mã người chạy không chứa bí mật. Lệnh dưới tạo nguồn, đóng binlog, dừng và kiểm tra đã mất nguồn, sau đó mới tạo các đích. Mỗi lượt có mã ngẫu nhiên khác nhau. Không cần sao chép `.env` hay dừng MySQL đang dùng.

```powershell
pwsh -NoProfile -File ./scripts/test-r2-recovery.ps1 -Fixture -Operator operator01
if ($LASTEXITCODE -ne 0) { throw 'Diễn tập chưa đạt. Đọc report.json của lượt này.' }
```

3. Lấy đường dẫn sau chữ `Evidence` của chính lượt chạy. Kiểm tra `status`, bảy mục `cases`, `checks` và nhật ký đọc kho trong cùng thư mục. Nếu có lỗi, giữ bằng chứng, tìm nguyên nhân và chạy lại từ đầu. Không dùng lại project trước. `NOT_RUN` nghĩa là ca đó chưa chạy.
4. Đề nghị một người vận hành khác bắt đầu ở bước 1 với bản mã nguồn sạch và lệnh dưới. Người đó cần tự đối chiếu kết quả, ghi mã lượt chạy, UUID mới, ID backup, SHA256, mốc dừng và xác nhận các bảng đã kiểm tra. Lượt rút gọn chỉ xác nhận DR-01 và DR-02.

```powershell
pwsh -NoProfile -File ./scripts/test-r2-recovery.ps1 -Fixture -CoreOnly -Operator operator02
if ($LASTEXITCODE -ne 0) { throw 'Chưa xác nhận được hai ca khôi phục.' }
```

### Dữ liệu và tiêu chí đạt

Nguồn thử dùng bộ nhớ tạm và không nối mạng. Mỗi schema có một dòng A và một bản ghi Flyway thành công. Sau snapshot, file đầu thêm cột `rating`, file giữa thêm một dòng đánh dấu, file cuối chứa B cập nhật đánh giá và tạo tài khoản trong cùng giao dịch. C xóa tài khoản A ngay trong giây B commit. D tạo tài khoản khác sau đó. Script đọc mốc commit từ binlog, kiểm tra trạng thái nguồn rồi loại bỏ container nguồn. CLI chỉ được đọc kho qua HTTPS.

| Ca | Phép thử | Điều kiện đạt |
|---|---|---|
| DR-01 | Chỉ Full Backup, ẩn toàn bộ binlog | Sáu dòng A, chưa có cột mới, B hay D. Không có yêu cầu tới binlog. |
| DR-02 | Chọn giây chung của B và C, sau đó chọn vị trí ngay trước C | `AMBIGUOUS_SECOND` ở lần đầu. Sau khi nạp có A, B, cột mới, dòng giữa, đúng điểm đánh giá và không có D. |
| DR-03 | Mất nguồn, không có state và manifest cũ, JWT hay khóa ghi | Cả hai ca phục hồi qua. Đích mới, mạng nội bộ, không công bố cổng, CLI không phân giải được `mysql`, kho chỉ nhận GET và HEAD cho các object cho phép. |
| DR-04 | Thiếu file đầu, thiếu file giữa, sai SHA256, gzip hỏng có SHA256 khớp, chọn giờ quá xa | Mỗi lần lập kế hoạch phải thất bại đúng lý do và đích vẫn trống. |
| DR-05 | Sai UUID, đổi metadata sau khi duyệt, có bảng đánh dấu và chạy hai lần nạp đồng thời | Bảng đánh dấu nguyên vẹn. Chỉ một phiên ghi, có đúng một cặp dấu audit. Phiên thua khóa trả mã 1 với `Recovery lock unavailable`, không có `RECOVERY_INCOMPLETE`. |
| DR-06 | Từ chối đọc archive, làm đầy vùng tạm riêng 4 MiB của CLI, ngắt phiên nạp mẫu | Đích lỗi giữa chừng giữ `INCOMPLETE`, không thể nạp lại. Phiên thắng ở DR-05 phải nạp lại đúng tệp đã bị ngắt trên UUID mới, cùng SHA256. |
| DR-07 | Chỉ có Full Backup, sau đó dùng chuỗi log có thông tin nguồn mâu thuẫn | DR-01 đạt. PITR dừng lần lượt với `MISSING_START` và `SOURCE_HISTORY_UNCERTAIN`. |

Các ca từ chối trước khi ghi dùng chung một đích trống đã kiểm tra lại. Phép thử ngắt kết nối chỉ nhắm phiên `doan1_import` đang thực hiện `SLEEP(12)` trong bản dump thử riêng trên chính đích này. Bản có thời gian chờ dùng cho DR-05 và DR-06 có SHA256 riêng trong `source.delayedDumpSha256`. DR-01 và DR-02 dùng bản gốc.

Script dừng các project do nó tạo, giữ volume và lưu báo cáo tại `target/recovery-drills/<mã lượt>/report.json` ngoài volume. Nếu lỗi, xem `failureReason` và `checks[].reason`. Script cố lưu nhật ký đã lọc trước khi dừng kho. Nếu thấy `requestLogUnavailable`, không dùng lượt đó để kết luận về truy cập kho. Thư mục lượt chạy có cả vật liệu TLS tạm và dump mẫu. Chỉ chia sẻ báo cáo cùng log yêu cầu đã lọc.

### Đọc bằng chứng

**Kiểm chứng nội dung và đo trên mẫu (giai đoạn 4).** Báo cáo phiên bản 1 ghi riêng `FULL_RESTORE` và `PITR_REPLAY`. Trên đích Full, xác minh nội dung tại snapshot và để PITR ở `NOT_RUN`. Trên đích PITR, Full ở `IMPORTED` vì đã phát lại log trước khi đọc lại. Chỉ xác nhận PITR sau khi đối chiếu 12 bảng theo dữ liệu dự kiến tại mốc B, gồm phiên bản, checksum và trạng thái thành công của Flyway. Mức `FIXTURE_CONTENT` chỉ áp dụng cho bộ dữ liệu mẫu. Luồng Admin có [phạm vi riêng](./BACKUP_RECOVERY.md#diễn-tập-restore).

Sau khi xác minh DR-01 và DR-02, script tạo tài khoản thử cục bộ chỉ có quyền đọc và thêm dòng ở bảng booking. Tài khoản phải đọc được dòng gốc, thêm và đọc lại dòng mẫu trong giao dịch, hoàn tác và xác nhận dòng thử đã biến mất. `setupToServiceProbeMs` đo từ lúc bắt đầu dựng từng đích đến hết phép thử này. Không tính thời gian tạo image, phát hiện sự cố hoặc chuyển lưu lượng ứng dụng. Tài khoản thử được gỡ sau khi kiểm tra.

| Lượt độc lập | Full đến phép thử booking | PITR đến phép thử booking | Phần sau mốc Full | Phần sau mốc PITR |
|---|---:|---:|---:|---:|
| 27/12/2026 · `doan1-dr-d-83f6482117a6` · DR-01 và DR-02 | 27,300 giây | 33,098 giây | 1,878 giây | 1,102 giây |
| 27/12/2026 · `doan1-dr-d-acda765f50bb` · DR-01 đến DR-07 | 27,723 giây | 32,083 giây | 1,803 giây | 1,102 giây |
| 28/12/2026 · `doan1-dr-d-42b4e2cb4310` · DR-01 đến DR-07 | 29,749 giây | 31,409 giây | 2,417 giây | 1,103 giây |

Đọc `excludedChanges` cùng `excludedTailMs`. Với Full, khoảng thời gian tính từ lúc quan sát snapshot sau dump trên nguồn đứng yên đến commit D. Năm thay đổi nằm ngoài bản sao gồm DDL, dòng giữa, B, C và D. Với PITR, khoảng thời gian từ commit B đến D gồm C bị loại có chủ đích và D hợp lệ phát sinh sau đó. Nếu khôi phục tới B, cần đối soát D trước khi mở ghi. Mỗi lượt tự động có nguồn, UUID và đích riêng. Không dùng các số này làm RPO/RTO của hệ thống đang vận hành.

**Đối chiếu DR-05 và DR-06.** Trong bộ thử, chỉ phiên nạp bị ngắt ở DR-06 được phép báo `RECOVERY_INCOMPLETE`. Với DR-05, chờ cả hai phiên kết thúc, kiểm tra mã thoát, đúng một cặp `INCOMPLETE` rồi `STRUCTURE_VERIFIED` cùng mã kế hoạch và kết quả truy vấn độc lập. Nếu chỉ còn `INCOMPLETE`, giữ nguyên đích để điều tra và dùng đích mới khi thử lại.

- `source` chứa mã bản sao, SHA256, tên và kích thước các file, tọa độ snapshot và điểm dừng. `checks` ghi lệnh, mốc yêu cầu, mốc chứng minh được, mã thoát và kết quả. Mã thoát 1 của CLI là kết quả đúng cho các ca từ chối có thông báo khớp. Script trả khác 0 khi điều kiện kiểm tra không đạt.
- `targets` ghi project, UUID, audit và các bảng đã hoặc chưa kiểm tra. Truy vấn độc lập kiểm tra đúng nội dung và số dòng của sáu bảng mẫu cùng sáu bảng Flyway. Kết quả chỉ áp dụng cho bộ mẫu.
- `setupMs` đo thời gian dựng và kiểm tra đích. `setupThroughReadbackMs` tính từ lúc bắt đầu dựng đến khi đối chiếu xong, gồm các phép thử từ chối trên cùng đích. `elapsedMs` của `plan` bao gồm khởi chạy, tải và xác minh. `restore` tải lại và kiểm tra trước khi ghi. `getServerUs` là tổng thời gian phục vụ GET tại kho theo đích, gồm cả lần thử lỗi. Không cộng các số này thành thời gian mạng.
- `importMs`, `replayMs` và `structureCheckMs` lấy từ Performance Schema của phiên nạp thành công, lần lượt từ lệnh tạo DB đầu tiên, khi bắt đầu phát lại và khi kiểm tra đến lúc nhả khóa. `independentCheckMs` đo riêng truy vấn đối chiếu. `tmpPeakBytes` là mức sử dụng cao nhất quan sát được trong vùng tạm CLI lấy mẫu khoảng 40 ms. `mysqlKiB` đo thư mục MySQL trước khi dừng, không phải đỉnh ổ đĩa máy chủ.
- Không có thời điểm sự cố thật hay giao dịch cuối trên máy đã mất để tính khoảng dữ liệu bị mất. Thời gian cho đến lúc được phép mở lại dịch vụ chưa đo. `STRUCTURE_VERIFIED` không cho phép chuyển ứng dụng hay mở ghi.

### Điều kiện còn phải kiểm chứng trên R2

Bộ mô phỏng chỉ phục vụ các khóa biết trước, kiểm tra ID tài khoản mẫu và từ chối thao tác ghi. Nó không kiểm chứng chữ ký, phân quyền, List, TLS hay đường truyền của Cloudflare. Không chỉnh endpoint của script sang kho thật. Để nghiệm thu trên R2, cần bucket thử riêng với dữ liệu tổng hợp, người chuẩn bị có quyền ghi riêng và người phục hồi chỉ có List/Get/Head. Dùng hướng dẫn vận hành 1B và 1C trên các đích mới trong môi trường thử, đối chiếu nhật ký kho và ghi nhận kết quả độc lập trước khi đóng mốc này.
