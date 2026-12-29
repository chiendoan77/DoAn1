# Chạy local và triển khai

## Mục đích và prerequisites

Docker Compose hiện phục vụ local development, không phải production deployment. Cần Docker Desktop đang chạy; tạo RSA keypair local theo [SECURITY.md](./SECURITY.md) trước khi bật stack. Dùng secret/key riêng cho mỗi môi trường, không commit `.env`.

## Chọn cấu hình Docker

Chạy các lệnh từ thư mục gốc. `docker-compose.yml` là cấu hình duy nhất của ứng dụng. Giữ tên project `doan1` để dùng lại các volume hiện có.

| Nhu cầu | Cách chạy |
|---|---|
| Chạy ứng dụng | `docker compose up -d --build` |
| Bật thêm Mailpit, Nginx hoặc MySQL phục vụ diễn tập qua Admin | Dùng `--profile mail`, `--profile nginx` hoặc `--profile recovery` trước `up`. Có thể kết hợp nhiều profile. |
| Khôi phục khi mất hệ thống chính | Dùng [quy trình recovery độc lập](./BACKUP_RECOVERY.md) với project mới và các file trong `docker/recovery/`. |

Các dịch vụ Java dùng chung `back-end/Dockerfile`. Target mặc định `service` chạy ứng dụng Java. Target `backup` có thêm công cụ MySQL cho Backup và CLI khôi phục. Frontend dùng `front-end/Dockerfile` để build Next.js.

## Cấu hình môi trường và secrets

Toàn bộ secret và thông tin xác thực được truyền qua biến môi trường. Tạo `.env` từ `.env.example` ở repository root, thay mọi `change_me_*`, và không commit `.env`:

```sh
cp .env.example .env
```

PowerShell tương đương: `Copy-Item .env.example .env`.

- **Biến bắt buộc:** Compose báo lỗi nếu thiếu biến được khai báo `${VARIABLE:?message}`. Nhóm bắt buộc gồm MySQL root/backup/recovery password, sáu `*_DB_PASSWORD`, RabbitMQ/Grafana password, cặp JWT Base64, service `*_API_KEY`, SMTP password, credential R2 backup/restore/profile-image và `BOOTSTRAP_ADMIN_PASSWORD`. `.env.example` liệt kê tên cụ thể; placeholder chỉ đủ để Compose phân tích cấu hình, không phải credential hợp lệ.
- **Tính tùy chọn theo chức năng:** `BOOTSTRAP_ADMIN_ENABLED` mặc định `false`; password reset và Notification email cũng tắt mặc định. SMTP/R2 credentials vẫn cần giá trị không rỗng để Compose nội suy, nhưng phải là credential thật trước khi bật chức năng tương ứng. `BOOTSTRAP_ADMIN_PASSWORD` chỉ được dùng để tạo Admin khi bật bootstrap.
- **Database (MySQL):** `MYSQL_ROOT_PASSWORD` dành cho quản trị/khởi tạo và healthcheck, không truyền vào service nghiệp vụ; sáu domain service dùng cặp biến `IDENTITY_DB_*`, `PROFILE_DB_*`, `CATALOG_DB_*`, `BOOKING_DB_*`, `REVIEW_DB_*` và `NOTIFICATION_DB_*`, mỗi tài khoản chỉ có quyền trên schema sở hữu. `MYSQL_BACKUP_USERNAME`/`MYSQL_BACKUP_PASSWORD` là credential vận hành riêng. Mặc định không cho phép root password rỗng.
- **Message Broker & Monitoring:** `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `GRAFANA_ADMIN_USER`, `GRAFANA_ADMIN_PASSWORD`.
- **JWT Keypair:** `JWT_PRIVATE_KEY_BASE64`, `JWT_PUBLIC_KEY_BASE64` (RS256 3072-bit sinh theo hướng dẫn tại [SECURITY.md](./SECURITY.md)).
- **Inter-Service API Keys:** Mỗi khóa bảo vệ một giao tiếp nội bộ riêng (`PROFILE_IDENTITY_API_KEY`, `CATALOG_PROFILE_API_KEY`, `BOOKING_PROFILE_API_KEY`, v.v.) và phải dài ít nhất 32 ký tự. Dùng cùng một giá trị ở hai service của từng cặp, nhưng không dùng chung khóa giữa các cặp; thay toàn bộ placeholder trong `.env` trước khi chạy.
- Riêng luồng Booking gọi Catalog dùng hai tên biến cho cùng một khóa. Đặt `BOOKING_CATALOG_API_KEY` và `CATALOG_BOOKING_API_KEY` giống hệt nhau. Nếu lệch, khi đặt lịch có thể nhận 400 “Gói dịch vụ không còn khả dụng.” dù gói đã duyệt. Xem [Booking](./services/booking/README.md#cấu-hình).
- **Tắt Seed demo mặc định:** Hệ thống tắt mặc định toàn bộ dữ liệu mẫu / bootstrap account (`BOOTSTRAP_ADMIN_ENABLED=false`). Khi cần khởi tạo tài khoản quản trị viên cho môi trường phát triển cục bộ, bật `BOOTSTRAP_ADMIN_ENABLED=true` và cung cấp đầy đủ `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PHONE`, `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_PASSWORD` (tối thiểu 12 ký tự) và `BOOTSTRAP_ADMIN_FULL_NAME` trong `.env`.
- **Email:** Password reset và Notification email đều tắt mặc định. SMTP credentials và `NOTIFICATION_IDENTITY_API_KEY` chỉ đặt trong `.env`, không commit. API password reset không trả token trong response.

### Tạo JWT key trên Linux/macOS

Cần OpenSSL, `sh` và `make` nếu dùng target Makefile. Chạy `make keys` hoặc `sh scripts/generate-jwt-keys.sh`; script tạo RSA 3072-bit tạm thời và in hai dòng Base64 (`JWT_PRIVATE_KEY_BASE64`, `JWT_PUBLIC_KEY_BASE64`) ra terminal. Dán giá trị vào `.env`; script không tự sửa file. PowerShell dùng hướng dẫn trong [SECURITY.md](./SECURITY.md).

## Makefile và kiểm tra cấu hình

Từ repository root: `make up` build/chạy stack detached, `make logs` theo dõi log, `make down` dừng stack. Kiểm tra cấu hình trước khi chạy bằng `docker compose config -q`. Các target `make test-backend` và `make test-frontend` cùng lệnh test trực tiếp được mô tả trong [Development Guide](./DEVELOPMENT_GUIDE.md); full-stack browser test cần profile `mail` và cấu hình theo [Testing Strategy](./TESTING_STRATEGY.md).

## Thử email local với Mailpit

Mailpit chạy riêng trong Docker profile `mail`, không được bật mặc định. Từ repository root:

1. Tạo `.env` từ `.env.example`; giữ `PASSWORD_RESET_EMAIL_ENABLED=false` và `NOTIFICATION_EMAIL_ENABLED=false` cho tới khi cấu hình xong.
2. Với SMTP local, đặt `IDENTITY_SMTP_HOST=mailpit`, `IDENTITY_SMTP_PORT=1025`, `IDENTITY_SMTP_AUTH=false`, `IDENTITY_SMTP_STARTTLS=false`. Notification dùng các biến `NOTIFICATION_SMTP_*` tương ứng.
3. Nếu bật Notification email, sinh một khóa nội bộ riêng (ít nhất 32 ký tự ngẫu nhiên) và đặt cùng giá trị vào `NOTIFICATION_IDENTITY_API_KEY`; bật `NOTIFICATION_EMAIL_ENABLED=true`. Không dùng lại `PROFILE_IDENTITY_API_KEY`.
4. Khởi động stack với `docker compose --profile mail up --build -d`. Mailpit chỉ bind vào loopback máy local:
   - SMTP: `localhost:1025`
   - Inbox: `http://localhost:8025`
5. Bật `PASSWORD_RESET_EMAIL_ENABLED=true`, đăng ký hoặc dùng tài khoản local có email, mở `http://localhost:3000/forgot-password`, gửi yêu cầu quên mật khẩu. Mở Mailpit để đọc thư và theo liên kết đặt mật khẩu mới.
6. Để kiểm tra email thông báo, bật `NOTIFICATION_EMAIL_ENABLED=true` sau khi cấu hình service key; phát sinh một sự kiện nghiệp vụ có notification và kiểm tra email trong cùng Inbox.

Có thể tạo khóa service trong PowerShell (đầu ra chỉ để điền vào `.env` local):

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
[Convert]::ToBase64String($bytes)
$rng.Dispose()
```

Gmail SMTP dùng `smtp.gmail.com:587`, `AUTH=true`, `STARTTLS=true`; điền username và **Google App Password** vào các biến Identity/Notification tương ứng. Không dùng mật khẩu Gmail thường và không đưa App Password vào Git.

## Khởi động và theo dõi

Từ repository root, chạy `docker compose up --build` để build frontend, Gateway và các service, khởi tạo MySQL/RabbitMQ, và chờ health checks. Dùng `docker compose up --build -d` để chạy detached.

Kiểm tra container với `docker compose ps`; xem log bằng `docker compose logs -f <service-name>` hoặc `docker compose logs -f`. Lệnh cụ thể và workflow phát triển được liên kết tại [DEVELOPMENT_GUIDE.md](./DEVELOPMENT_GUIDE.md).

### Giới hạn tài nguyên Compose

Compose đặt giới hạn bộ nhớ để các container không chiếm quá mức tài nguyên máy phát triển: Identity/Catalog/Booking/Review/Notification và API Gateway mỗi service 512 MiB; Profile 768 MiB vì runtime baseline đã dùng gần 385 MiB; `backup-service` 768 MiB; frontend 320 MiB; MySQL chính 768 MiB và MySQL recovery 512 MiB; RabbitMQ 320 MiB; Prometheus/Jaeger mỗi container 192 MiB; Grafana 192 MiB; Mailpit và Nginx mỗi container 128 MiB. Các service Java dùng `-XX:MaxRAMPercentage=75` để giới hạn heap theo memory limit và chừa phần cho metaspace, thread stack cùng bộ nhớ native. Nếu bật đồng thời mọi profile, tổng memory limit là 7.360 MiB; nên dành tối thiểu 8 GiB cho Docker Desktop.

## Local ports

Các host ports bind vào `127.0.0.1`; đây không phải cấu hình public.

| Thành phần | URL/port mặc định |
|---|---|
| Frontend | `http://localhost:3000` |
| API Gateway (API entry point) | `http://localhost:8080` |
| MySQL (local development) | `localhost:${MYSQL_PORT:-3306}` |
| Identity | `http://localhost:8081` |
| Booking | `http://localhost:8083` |
| Profile | `http://localhost:8085` |
| Catalog | `http://localhost:8086` |
| Notification | `http://localhost:8087` |
| Review | `http://localhost:8088` |
| RabbitMQ Management | `http://localhost:${RABBITMQ_MANAGEMENT_PORT:-15672}` (credential trong `.env`) |
| Prometheus | `http://localhost:${PROMETHEUS_PORT:-9090}` |
| Grafana | `http://localhost:${GRAFANA_PORT:-3001}` (credential trong `.env`) |
| Jaeger UI | `http://localhost:${JAEGER_UI_PORT:-16686}` |

MySQL được publish chỉ trên loopback host tại `127.0.0.1:${MYSQL_PORT:-3306}` để truy cập local; đặt `MYSQL_PORT` trong `.env` để đổi host port. Cổng nội bộ MySQL giữa các container vẫn là `3306`. Ví dụ cấu hình nằm trong [.env.example](../.env.example).

Integration client chỉ dùng Gateway. Các service port được publish loopback cho debug local, không được expose trong môi trường public. RabbitMQ publish cổng AMQP `${RABBITMQ_PORT:-5672}` và UI `${RABBITMQ_MANAGEMENT_PORT:-15672}` chỉ trên loopback cho phát triển local. Cấu hình tài khoản RabbitMQ và Grafana qua `.env`; không còn mật khẩu mặc định trong Compose.

## Dừng và dữ liệu local

Compose mặc định dùng tên dự án `doan1`. Khi clone sang thư mục khác trên cùng Docker Engine, bạn vẫn dùng lại volume `doan1_mysql-data` và các volume khác của dự án nếu chúng còn tồn tại. Giữ lại cấu hình `.env` cũ, đặc biệt là mật khẩu MySQL và tài khoản của các service. Nếu cần dữ liệu cũ, hãy kiểm tra bằng `docker volume inspect doan1_mysql-data` trước khi chạy `docker compose up`. Nếu thiếu volume, Compose sẽ tạo volume mới.

Khi chuyển thư mục, chạy `docker compose down` ở bản cũ trước khi khởi động bản mới. Các bản clone mặc định cùng quản lý một stack. Chỉ dùng `-p` hoặc `COMPOSE_PROJECT_NAME` với tên khác khi muốn tách riêng stack và dữ liệu, ví dụ cho CI.

Dừng stack foreground bằng `Ctrl+C`; chạy detached thì dùng `docker compose down`. Volume MySQL được giữ lại sau khi dừng. `docker compose down --volumes` xóa volume dữ liệu local; chỉ dùng khi chủ ý reset data, không chạy trên dữ liệu cần giữ.

Các port có thể override qua biến trong `.env`; xem `docker-compose.yml` để biết tên chính xác. Không sửa `API_GATEWAY_URL` của frontend thành một service URL.

## Database và migrations

Identity, Profile, Catalog, Booking, Review và Notification dùng Flyway. MySQL init tạo sáu tài khoản service riêng trên volume mới; quyền `ALL PRIVILEGES` được giới hạn vào schema tương ứng để Flyway có thể quản lý DDL. Với volume đã tồn tại, sau khi thêm các biến `*_DB_USERNAME`/`*_DB_PASSWORD` vào `.env`, chạy `docker compose exec -T mysql bash /docker-entrypoint-initdb.d/003-create-service-users.sh` một lần rồi khởi động lại domain services. Script idempotent; không xóa volume để tạo tài khoản. Tài khoản backup là ngoại lệ vận hành có quyền đọc các schema cần sao lưu.

Trước khi nâng cấp database có dữ liệu: backup, phục hồi vào môi trường riêng, chạy migration, đối chiếu số lượng/constraint và xác nhận rollback/restore.

## Profile image storage

Profile dùng một kho R2 cho ảnh JPEG, PNG hoặc WebP tối đa 5 MB. Đặt `PROFILE_IMAGE_BUCKET` (mặc định `doan1`) và `PROFILE_IMAGE_PUBLIC_BASE_URL` (URL HTTPS công khai của kho). Ảnh khách hàng nằm trong `customers/`, ảnh nhà cung cấp trong `providers/`. Cấu hình `R2_ACCOUNT_ID` và cặp khóa riêng `PROFILE_IMAGE_R2_ACCESS_KEY_ID`, `PROFILE_IMAGE_R2_SECRET_ACCESS_KEY` cho kho ảnh.

Khi nâng cấp, thay hai cặp biến theo vai trò bằng cặp biến chung. Nếu trước đây dùng hai kho khác nhau, hãy đối chiếu tệp và URL cũ trước khi chuyển. Ứng dụng không tự chuyển tệp hoặc sửa URL đã lưu.

**Khôi phục riêng.** Full Backup và binlog dùng chung bucket riêng tư `R2_BUCKET=backup`. Dùng cặp khóa chỉ đọc `R2_RESTORE_ACCESS_KEY_ID`, `R2_RESTORE_SECRET_ACCESS_KEY` để đọc cả hai. Xem [phạm vi khôi phục ảnh](./BACKUP_RECOVERY.md#khôi-phục-ảnh-hồ-sơ).

## Database Backup và PITR

Sau khi cấu hình Cloudflare R2 trong `.env`, backup worker chạy định kỳ theo `BACKUP_SCHEDULE_SECONDS` và archive Binlog theo `BACKUP_BINLOG_ARCHIVE_SECONDS`.

```powershell
# Nếu nâng cấp từ Python worker, hãy dừng container cũ trước khi chạy service mới.
docker compose up --build -d mysql backup-service api-gateway
docker compose --profile recovery up --build -d mysql-recovery
docker compose logs -f backup-service
docker compose ps
```

Mở `http://localhost:3000/admin/backups` bằng tài khoản ADMIN để tạo Full Backup, xem trạng thái và khởi tạo PITR trên recovery instance. Restore không ghi đè MySQL chính. Chi tiết object R2, SHA256, độ chính xác stop position/datetime và giới hạn nằm trong [Backup và Recovery](./BACKUP_RECOVERY.md).

## Cấu hình TLS Reverse Proxy và CORS (Nginx)

Repository đã cung cấp cấu hình mẫu cho Nginx Reverse Proxy xử lý TLS termination tại `docker/nginx/nginx.conf`:
- **Chuyển hướng toàn bộ HTTP sang HTTPS** (port 80 -> 443).
- **TLS Protocols & Ciphers an toàn:** TLSv1.2, TLSv1.3.
- **Security Headers:** `Strict-Transport-Security`, `X-Frame-Options: SAMEORIGIN`, `X-Content-Type-Options: nosniff`.
- **CORS Handling ở Proxy:** Khi định tuyến qua Nginx, mọi CORS header được kiểm soát tập trung tại Reverse Proxy thay vì hardcode ở từng microservice.
- **Tạo chứng chỉ SSL tự ký (cho local test):**
  ```powershell
  openssl req -x509 -nodes -days 365 -newkey rsa:2048 -keyout docker/nginx/server.key -out docker/nginx/server.crt -subj "/CN=localhost"
  ```

## Production — chưa được chứng nhận

Repository chưa cung cấp production domain, TLS termination, secrets manager, network policy, rate limiting toàn cục (Gateway chỉ giới hạn `/api/auth/**`), log aggregation hoặc CI/CD. Trước khi public:

1. Chỉ expose reverse proxy/API Gateway bằng HTTPS; không expose MySQL, RabbitMQ hoặc từng service port.
2. Thay mọi credential local và dùng RSA private key/API key/RabbitMQ/DB secrets được quản lý an toàn.
3. Cấu hình allowlisted CORS origins, firewall/network policy và rate limiting.
4. Diễn tập backup/restore với Cloudflare R2 thật và migration rehearsal.
5. Xác minh health checks, outbox/broker recovery, metrics/traces, central logs và alerting.
6. Chạy contract/E2E/security tests trong staging trước rollout.

Do các mục này chưa được xác minh, Compose chỉ được dùng cho môi trường phát triển cá nhân.
