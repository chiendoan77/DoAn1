CREATE TABLE admin_audit_logs (
    id          BINARY(16)    NOT NULL PRIMARY KEY,
    admin_id    BINARY(16)    NOT NULL,
    action      VARCHAR(64)   NOT NULL,
    target_type VARCHAR(64)   NOT NULL,
    target_id   VARCHAR(36)   NOT NULL,
    detail      VARCHAR(1000) NULL,
    created_at  TIMESTAMP(6)  NOT NULL,
    INDEX idx_admin_audit_logs_admin_created (admin_id, created_at),
    INDEX idx_admin_audit_logs_target (target_type, target_id)
);
