# Identity & Access requirements and status

## Ownership

Identity owns accounts, credentials, roles, active/suspended account status, and account-status audit history. Profile calls Identity's internal status API; services do not read Identity's database. Admin is a role, not a separate service.

## Implemented

- Register CUSTOMER/PROVIDER and authenticate by email or phone.
- New accounts must verify their email with an emailed 8-digit, one-time code before login. Codes expire after 10 minutes, allow at most 5 failed attempts, and can be resent after a 60-second cooldown; existing accounts remain verified.
- BCrypt password hashing and RS256 access JWT with issuer/audience checks.
- Opaque refresh token rotation; database stores SHA-256 hash and family revocation state.
- `GET /api/me` and optional bootstrap Admin.
- Login rejects non-ACTIVE accounts.
- Admin paginated account listing (`GET /api/admin/users`) and `PATCH /api/admin/users/{accountId}/status` with required reason and audit record; `/admin/accounts` provides the corresponding interface.
- Internal account-status lookup for Profile; Flyway-managed schema.

## Not implemented

- Phone verification is not implemented. Password reset via SMTP remains disabled until configured.
- Immediate access-token revocation (access tokens remain valid until TTL), mTLS/service-token authorization.
- Admin user search and role-management workflow; Admin accounts are read-only from the status interface.

## Security rules

Registration cannot self-assign ADMIN. Protected APIs check signed identity and role/ownership in the owning service. API keys are server-to-server only. Local Compose RS256 keypair and credentials are for development, not production.
