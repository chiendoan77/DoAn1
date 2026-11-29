ALTER TABLE provider_profiles
    ADD COLUMN rejection_reason VARCHAR(500) NULL AFTER status;
