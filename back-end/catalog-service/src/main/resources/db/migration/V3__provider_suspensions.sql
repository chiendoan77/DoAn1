-- Local copy of profile-service suspension state, fed by ProviderSuspensionChanged events.
-- Used only to hide a suspended provider's packages from the public catalog.
CREATE TABLE provider_suspensions (
    provider_id VARCHAR(36) NOT NULL PRIMARY KEY,
    suspended BOOLEAN NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL
);
