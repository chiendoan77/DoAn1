ALTER TABLE accounts
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN email_verification_code_hash VARCHAR(60) NULL,
    ADD COLUMN email_verification_expires_at TIMESTAMP(6) NULL,
    ADD COLUMN email_verification_sent_at TIMESTAMP(6) NULL,
    ADD COLUMN email_verification_attempts INT NOT NULL DEFAULT 0;
