# Identity & Access database

Identity sở hữu schema `doan1_identity` (mặc định trong cấu hình local); service khác không đọc trực tiếp schema này.

| Bảng | Dữ liệu chính |
|---|---|
| `accounts` | UUID, email, phone number, username, full name, BCrypt password hash, role (`CUSTOMER`/`PROVIDER`/`ADMIN`), status (`ACTIVE`/`SUSPENDED`), email verification state/code hash/expiry/sent time/failed attempts, thời điểm tạo. Email, phone và username có unique constraint. |
| `account_status_history` | Account ID, Admin ID, trạng thái cũ/mới, reason và timestamp; tham chiếu ID không tạo foreign key liên service. |
| `refresh_tokens` | Token ID, account ID, family ID, SHA-256 token hash, expiry, revoked time và created time; không lưu raw refresh token. |
| `password_reset_tokens` | Token ID, account ID, SHA-256 token hash, expiry, used flag và created time. |

Schema `doan1_identity` dùng Flyway và Hibernate `ddl-auto: validate`. Migration V1 tạo accounts; V2 thêm status với default ACTIVE; V3 tạo audit history; V4 tạo refresh-token storage; V5 đổi `refresh_tokens.token_hash` sang `VARCHAR(64)` để khớp mapping JPA; V6 tạo `password_reset_tokens`; V7 thêm account lockout; V8 thêm trạng thái xác thực email và metadata challenge, mặc định account hiện hữu đã xác thực. Mã xác thực chỉ lưu BCrypt hash. Admin logout bằng refresh token hợp lệ sẽ thu hồi và xóa refresh-token rows của account đó; account và audit history vẫn được giữ. Test dùng H2.
