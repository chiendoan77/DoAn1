package com.doan1.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "category_history")
public class CategoryHistory {
    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID id;

    @Column(name = "category_id", nullable = false, length = 40)
    private String categoryId;

    @Column(name = "admin_id", nullable = false)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID adminId;

    @Column(nullable = false, length = 24)
    private String action;

    @Column(length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CategoryHistory() {
    }

    public CategoryHistory(String categoryId, UUID adminId, String action, String reason) {
        this.id = UUID.randomUUID();
        this.categoryId = categoryId;
        this.adminId = adminId;
        this.action = action;
        this.reason = reason;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getCategoryId() { return categoryId; }
    public UUID getAdminId() { return adminId; }
    public String getAction() { return action; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
