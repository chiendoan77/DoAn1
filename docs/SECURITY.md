# Baseline bảo mật

Đây là baseline bảo mật; các điểm hiện trạng bên dưới chưa được xác minh như production-ready.

- Băm mật khẩu bằng cơ chế chuyên dụng cho password (không mã hóa thuận nghịch/không lưu plaintext).
- Không commit secret, token, credential hoặc dữ liệu cá nhân thật; cấu hình bằng environment/secret store theo môi trường.
- Backend xác thực và phân quyền tại mỗi API; kiểm tra role lẫn ownership của tài nguyên.
- Nếu dùng JWT: xác thực chữ ký, issuer/audience/expiry theo cấu hình; không tin role do client tự gửi.
- Validate dữ liệu vào, giới hạn loại/kích thước upload nếu có; không cho client gửi trạng thái nội bộ tùy ý.
- Không expose database và port service nội bộ ra Internet.
- Không log mật khẩu, token hoặc dữ liệu thanh toán nhạy cảm.
- Admin actions cần giới hạn quyền; audit log có cần thiết và thời hạn lưu nào cần được chốt.
- Hiện Identity ghi audit khi Admin đổi account status; chưa có audit cho mọi Catalog/Profile admin action.
- Identity ký JWT bằng RS256; Gateway và services xác minh bằng public key và kiểm tra issuer/audience. Role/ownership vẫn phải được xác minh tại service sở hữu API.
- RabbitMQ integration hiện dùng API credentials qua environment; mTLS/service tokens và rotation chưa triển khai.
- Admin Portal xác thực bằng JWT với role `ADMIN`. API key dành riêng cho server-to-server, có scope/rotation/revocation; tuyệt đối không nhúng key trong browser.
- Luồng restore trực tiếp schema MySQL chính đã bị gỡ; chỉ giữ PITR sang recovery instance. Không còn tài khoản restore riêng trong Compose hoặc environment mẫu.
- `@RequiresRole` có thể đặt ở class hoặc method; Gateway kiểm tra route trước, service là lớp authorization thứ hai. Test tự phát hiện phải quét endpoint thực tế thay vì danh sách controller cố định.
- Payment callbacks phải xác minh provider signature, có idempotency và không tin client redirect là bằng chứng thanh toán.
- Thiết kế CORS, CSRF/cookie-token, rate limiting, TLS và quản lý session sau khi chọn cách triển khai/xác thực.

Refresh token có rotation/revoke theo token family; access JWT stateless vẫn có hiệu lực tới hết TTL sau logout. Gateway chỉ có rate limit cho `/api/auth/**` (10 request/60 giây theo IP + path, lưu trong bộ nhớ từng instance); chưa có rate limit toàn cục hoặc phân tán. API key rotation, production TLS/secret store, mTLS/service identity, central audit và threat model còn thiếu. Compose credentials chỉ dành cho local.

### Cấu hình Compose và MySQL

- Mọi mật khẩu, JWT key và service API key được yêu cầu rõ ràng qua `.env`; giá trị `change_me_*` trong `.env.example` chỉ là placeholder, không dùng để chạy ứng dụng thật.
- Sáu domain service dùng tài khoản MySQL riêng, mỗi tài khoản được cấp `ALL PRIVILEGES` chỉ trên schema do service sở hữu để Flyway có thể tạo/cập nhật cấu trúc. Không truyền MySQL root credentials vào các service nghiệp vụ.
- `backup-service` là thành phần vận hành, không phải service nghiệp vụ; tài khoản backup hiện cần đọc các schema để tạo bản sao lưu và có quyền binlog cần thiết. Đây là ngoại lệ chưa đáp ứng quy tắc tuyệt đối “không cấp quyền chéo schema”; cần quyết định riêng nếu muốn thay đổi thiết kế backup.
- Script tạo tài khoản chạy tự động khi MySQL khởi tạo volume mới. Với volume đã có, sau khi thêm biến DB riêng vào `.env`, chạy script một lần bằng `docker compose exec -T mysql bash /docker-entrypoint-initdb.d/003-create-service-users.sh`, rồi khởi động lại các service. Không xóa volume để áp dụng thay đổi này.
- MySQL, RabbitMQ và các cổng host của stack chỉ bind vào `127.0.0.1`; giao tiếp nội bộ dùng Docker network.

### Kho backup và dữ liệu phục hồi

- Dùng bucket riêng tư dành cho một lịch sử MySQL. Tắt truy cập công khai và không kết nối tên miền hay đường dẫn phân phối ảnh. Tách quyền quản trị bucket, ghi backup, đọc phục hồi và tải ảnh. Giới hạn từng token trong đúng bucket. Xem [quyền token R2](https://developers.cloudflare.com/r2/api/tokens/).
- Nếu kho ảnh trùng kho backup, worker chặn ghi. Không mở rộng quyền để bỏ qua chặn. Nếu đã từng dùng chung, coi đây là nguy cơ lộ dữ liệu. Báo người phụ trách, hạn chế truy cập công khai theo quy trình sự cố, giữ lại lịch sử truy cập và danh mục object, rà soát phạm vi, thay khóa dùng chung. Giữ đường đọc riêng cho bản sao cũ trong suốt quá trình. Không thử tải dump qua URL công khai.
- Hạn chế người có quyền đọc biến môi trường, volume, log, báo cáo và trang Admin. Bật mã hóa ổ đĩa lưu dữ liệu tạm và bản lưu bằng chứng theo chính sách triển khai. Gzip và SHA256 không bảo mật nội dung. Không đưa khóa vào tham số lệnh, ảnh chụp, vé hỗ trợ hoặc tệp Git. Tránh in cấu hình Compose đã nội suy.
- Xem [phạm vi khóa object, thay khóa và dọn dữ liệu tạm](./BACKUP_RECOVERY.md#bảo-vệ-r2-và-dữ-liệu-tạm-giai-đoạn-7).

### Actuator và metrics

Actuator của API Gateway lắng nghe trên cổng quản lý nội bộ `8089`, không publish ra host; Prometheus scrape metrics qua `api-gateway:8089`. Compose healthcheck cũng dùng cổng này. Gateway không chuyển tiếp route `/actuator/**`; Nginx chỉ chuyển `/api/**` tới Gateway, còn `/actuator/prometheus` không được expose công khai.

Kiểm tra từ máy host sau khi chạy stack (cả hai request phải trả `404`):

```sh
curl -i http://localhost:8080/actuator/prometheus
curl -k -i https://localhost/actuator/prometheus
```

Lệnh HTTPS áp dụng khi profile Nginx đang chạy với chứng chỉ local. `-k` chỉ dành cho chứng chỉ tự ký trong môi trường phát triển.

### API key giữa các service

Các endpoint `/internal/**` dùng `X-Service-Api-Key`; key được so sánh bằng `MessageDigest.isEqual` trên byte UTF-8 thông qua `ServiceApiKeyValidator` trong module `common`. Header thiếu/rỗng và cấu hình key rỗng bị từ chối; các endpoint vốn yêu cầu key dài tối thiểu 32 byte tiếp tục giữ ngưỡng đó. Giá trị key không được ghi log. Các endpoint quản trị (`/api/admin/**`) và provider (`/api/provider/**`) được kiểm quyền tự động bằng annotation `@RequiresRole` qua `RequiresRoleInterceptor`.

API key tĩnh hiện có giới hạn: phạm vi quyền không gắn với danh tính từng service và việc lộ một key có thể ảnh hưởng các luồng dùng chung key đó. Khi xoay key, cập nhật biến liên quan trong `.env` ở cả phía gọi và phía nhận, sau đó recreate/restart các service liên quan để hai bên dùng cùng giá trị. Hướng nâng cấp là service identity bằng JWT riêng cho từng service hoặc mTLS; chưa triển khai trong phạm vi hiện tại.

### Tạo khóa RS256 trên Linux/macOS

Từ repository root, chạy `make keys` hoặc:

```sh
sh scripts/generate-jwt-keys.sh
```

Script dùng OpenSSL tạo cặp RSA 3072-bit, xuất private PKCS#8 và public SubjectPublicKeyInfo dạng Base64, rồi in hai dòng để dán vào `.env`. Khóa tạm được tạo ngoài repository và xóa khi script kết thúc. Không commit khóa thật.

### Tạo khóa RS256 cho môi trường local

Tại PowerShell ở repository root, tạo keypair RSA 3072-bit và lưu Base64 DER vào `.env` (file được Git ignore):

```powershell
$rsa = [System.Security.Cryptography.RSA]::Create(3072)
$privateKey = [Convert]::ToBase64String($rsa.ExportPkcs8PrivateKey())
$publicKey = [Convert]::ToBase64String($rsa.ExportSubjectPublicKeyInfo())
@("JWT_PRIVATE_KEY_BASE64=$privateKey", "JWT_PUBLIC_KEY_BASE64=$publicKey") |
  Set-Content -Path .env -Encoding ascii
$rsa.Dispose()
```

Identity nhận PKCS#8 private key; Gateway/services chỉ nhận X.509 public key. Không dùng keypair này ở production; dùng secret manager và cơ chế rotation phù hợp.
