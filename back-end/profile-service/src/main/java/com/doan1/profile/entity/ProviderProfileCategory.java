package com.doan1.profile.entity;

import com.doan1.profile.enums.ProviderCategoryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class ProviderProfileCategory {
    @Column(name = "category_id", nullable = false, length = 40)
    private String categoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ProviderCategoryStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "reviewed_by_account_id", length = 16)
    @JdbcTypeCode(SqlTypes.BINARY)
    private UUID reviewedByAccountId;

    protected ProviderProfileCategory() {
    }

    public ProviderProfileCategory(String categoryId, ProviderCategoryStatus status) {
        this.categoryId = categoryId;
        this.status = status;
        this.requestedAt = Instant.now();
    }

    public String getCategoryId() { return categoryId; }
    public ProviderCategoryStatus getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public UUID getReviewedByAccountId() { return reviewedByAccountId; }

    public void approve(UUID reviewerId) {
        status = ProviderCategoryStatus.APPROVED;
        rejectionReason = null;
        review(reviewerId);
    }

    public void reject(UUID reviewerId, String reason) {
        status = ProviderCategoryStatus.REJECTED;
        rejectionReason = reason;
        review(reviewerId);
    }

    public void requestAgain() {
        status = ProviderCategoryStatus.PENDING;
        rejectionReason = null;
        requestedAt = Instant.now();
        reviewedAt = null;
        reviewedByAccountId = null;
    }

    private void review(UUID reviewerId) {
        reviewedAt = Instant.now();
        reviewedByAccountId = reviewerId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ProviderProfileCategory that)) return false;
        return Objects.equals(categoryId, that.categoryId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(categoryId);
    }
}
