ALTER TABLE bookings
    ADD COLUMN end_at TIMESTAMP(6) NULL AFTER scheduled_at,
    ADD COLUMN cancel_reason VARCHAR(500) NULL AFTER status;

UPDATE bookings
SET end_at = DATE_ADD(scheduled_at, INTERVAL COALESCE(package_duration_minutes, 60) MINUTE)
WHERE end_at IS NULL;

ALTER TABLE bookings
    MODIFY COLUMN end_at TIMESTAMP(6) NOT NULL;

CREATE INDEX idx_bookings_provider_slot ON bookings (provider_account_id, status, scheduled_at, end_at);
CREATE INDEX idx_bookings_customer_category_status ON bookings (customer_account_id, category_id, status);
