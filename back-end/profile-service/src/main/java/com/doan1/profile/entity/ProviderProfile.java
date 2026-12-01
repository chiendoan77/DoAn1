package com.doan1.profile.entity;

import com.doan1.profile.enums.ProviderStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "provider_profiles")
public class ProviderProfile {
    @Id
    private UUID id;

    @Column(name = "identity_account_id", nullable = false, unique = true)
    private UUID identityAccountId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone_number", length = 32)
    private String phoneNumber;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "provider_profile_categories", joinColumns = @JoinColumn(name = "provider_profile_id"))
    @Column(name = "category_id", nullable = false, length = 32)
    private Set<String> categoryIds;

    @Column(nullable = false, length = 500)
    private String address;

    @Column(name = "image_url", nullable = false, length = 2048)
    private String imageUrl;

    @Column(nullable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ProviderStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(nullable = false)
    private boolean suspended;

    @Column(nullable = false)
    private double rating;

    @Column(name = "review_count", nullable = false)
    private int reviewCount;

    @Column(name = "demo_fixture", nullable = false)
    private boolean demoFixture;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected ProviderProfile() {
    }

    public ProviderProfile(UUID identityAccountId, String fullName, Set<String> categoryIds,
            String address, String imageUrl, String description, ProviderStatus status) {
        this.id = UUID.randomUUID();
        this.identityAccountId = identityAccountId;
        this.fullName = fullName;
        this.categoryIds = Set.copyOf(categoryIds);
        this.address = address;
        this.imageUrl = imageUrl;
        this.description = description;
        this.status = status;
        this.rating = 0;
        this.reviewCount = 0;
        this.suspended = false;
        this.demoFixture = false;
        this.createdAt = Instant.now();
    }

    public ProviderProfile(UUID identityAccountId, String fullName, String phoneNumber, Set<String> categoryIds,
            String address, String imageUrl, String description, ProviderStatus status) {
        this(identityAccountId, fullName, categoryIds, address, imageUrl, description, status);
        this.phoneNumber = phoneNumber;
    }

    public ProviderProfile(UUID id, UUID identityAccountId, String fullName, Set<String> categoryIds,
            String address, String imageUrl, String description, ProviderStatus status,
            double rating, int reviewCount, boolean demoFixture, Instant createdAt) {
        this.id = id;
        this.identityAccountId = identityAccountId;
        this.fullName = fullName;
        this.categoryIds = Set.copyOf(categoryIds);
        this.address = address;
        this.imageUrl = imageUrl;
        this.description = description;
        this.status = status;
        this.rating = rating;
        this.reviewCount = reviewCount;
        this.demoFixture = demoFixture;
        this.suspended = false;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getIdentityAccountId() { return identityAccountId; }
    public String getFullName() { return fullName; }
    public String getPhoneNumber() { return phoneNumber; }
    public Set<String> getCategoryIds() { return categoryIds; }
    public String getAddress() { return address; }
    public String getImageUrl() { return imageUrl; }
    public String getDescription() { return description; }
    public ProviderStatus getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public boolean isSuspended() { return suspended; }
    public double getRating() { return rating; }
    public int getReviewCount() { return reviewCount; }
    public boolean isDemoFixture() { return demoFixture; }
    public long getVersion() { return version; }

    public void updateProfile(String fullName, String phoneNumber, Set<String> categoryIds,
            String address, String imageUrl, String description) {
        this.fullName = fullName;
        this.phoneNumber = phoneNumber;
        this.categoryIds = Set.copyOf(categoryIds);
        this.address = address;
        this.imageUrl = imageUrl;
        this.description = description;
        this.status = ProviderStatus.PENDING;
        this.rejectionReason = null;
    }

    public void setStatus(ProviderStatus status) { this.status = status; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public void setSuspended(boolean suspended) { this.suspended = suspended; }
    public void setRatingAndReviewCount(double rating, int reviewCount) {
        this.rating = rating;
        this.reviewCount = reviewCount;
    }
}
