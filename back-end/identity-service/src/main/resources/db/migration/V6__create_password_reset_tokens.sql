CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BINARY(16) NOT NULL PRIMARY KEY,
    account_id BINARY(16) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP(6) NOT NULL,
    used TINYINT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    INDEX idx_reset_token_hash (token_hash),
    INDEX idx_reset_account (account_id)
);
