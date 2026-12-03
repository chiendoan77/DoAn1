ALTER TABLE bookings
    MODIFY COLUMN category_id VARCHAR(40) NOT NULL;

ALTER TABLE booking_creation_locks
    MODIFY COLUMN scope_key VARCHAR(40) NOT NULL;
