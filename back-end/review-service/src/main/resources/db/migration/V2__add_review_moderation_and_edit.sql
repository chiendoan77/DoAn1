ALTER TABLE reviews
    ADD COLUMN hidden TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN hidden_reason VARCHAR(500) NULL,
    ADD COLUMN updated_at TIMESTAMP(6) NULL;

CREATE INDEX idx_reviews_target_hidden ON reviews (target_id, hidden, created_at);
