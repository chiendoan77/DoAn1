package com.doan1.review.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Ghi lại mọi thao tác kiểm duyệt đánh giá của ADMIN.
 */
@Entity
@Table(name = "admin_audit_logs")
public class ReviewAdminAuditLog {

    @Id
    private UUID id;

    @Column(name = "admin_id", nullable = false)
    private UUID adminId;

    @Column(nullable = false, length = 64)
    private String action;

    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;

    @Column(name = "target_id", nullable = false, length = 36)
    private String targetId;

    @Column(length = 1000)
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReviewAdminAuditLog() {}

    public ReviewAdminAuditLog(UUID adminId, String action, String targetType, String targetId, String detail) {
        this.id = UUID.randomUUID();
        this.adminId = adminId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.detail = detail;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
}
