ALTER TABLE provider_rating_reviews ADD COLUMN hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE provider_rating_reviews ADD COLUMN last_event_at TIMESTAMP(6) NULL;
