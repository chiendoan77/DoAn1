CREATE TABLE booking_creation_locks (
    id BINARY(16) NOT NULL PRIMARY KEY,
    scope_type VARCHAR(24) NOT NULL,
    scope_id BINARY(16) NOT NULL,
    scope_key VARCHAR(32) NOT NULL,
    CONSTRAINT uk_booking_creation_lock_scope UNIQUE (scope_type, scope_id, scope_key)
);

ALTER TABLE bookings
    ADD COLUMN admin_reviewed_by_account_id BINARY(16) NULL,
    ADD COLUMN admin_reviewed_at TIMESTAMP(6) NULL;
