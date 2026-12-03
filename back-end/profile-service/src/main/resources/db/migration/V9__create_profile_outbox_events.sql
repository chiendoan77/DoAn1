CREATE TABLE profile_outbox_events (
    id BINARY(16) NOT NULL PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    payload VARCHAR(10000) NOT NULL,
    exchange_name VARCHAR(100) NOT NULL,
    routing_key VARCHAR(120) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    published_at TIMESTAMP(6) NULL,
    INDEX idx_profile_outbox_status_created (status, created_at)
);
