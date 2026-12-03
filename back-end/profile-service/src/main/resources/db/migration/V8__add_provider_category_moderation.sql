ALTER TABLE provider_profile_categories MODIFY category_id VARCHAR(40) NOT NULL;
ALTER TABLE provider_profile_categories
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'PENDING';
ALTER TABLE provider_profile_categories
    ADD COLUMN rejection_reason VARCHAR(500) NULL;
ALTER TABLE provider_profile_categories
    ADD COLUMN requested_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
ALTER TABLE provider_profile_categories
    ADD COLUMN reviewed_at TIMESTAMP(6) NULL;
ALTER TABLE provider_profile_categories
    ADD COLUMN reviewed_by_account_id BINARY(16) NULL;

UPDATE provider_profile_categories
SET status = 'APPROVED'
WHERE provider_profile_id IN (
    SELECT id FROM provider_profiles WHERE status = 'APPROVED'
);

CREATE INDEX idx_provider_category_status_category
    ON provider_profile_categories (category_id, status);
