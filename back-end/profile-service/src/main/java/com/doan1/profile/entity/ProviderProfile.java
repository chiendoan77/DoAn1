package com.doan1.profile.entity;

import com.doan1.profile.enums.ProviderCategoryStatus;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "provider_profiles")
public class ProviderProfile {
  @Id private UUID id;

  @Column(name = "identity_account_id", nullable = false, unique = true)
  private UUID identityAccountId;

  @Column(name = "full_name", nullable = false, length = 120)
  private String fullName;

  @Column(name = "phone_number", length = 32)
  private String phoneNumber;

  // EAGER element collection: without batching, each provider in a page triggers its own
  // categories SELECT (N+1). BatchSize loads the categories of up to 50 providers per query.
  @ElementCollection(fetch = FetchType.EAGER)
  @BatchSize(size = 50)
  @CollectionTable(
      name = "provider_profile_categories",
      joinColumns = @JoinColumn(name = "provider_profile_id"))
  private Set<ProviderProfileCategory> categories;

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

  @Version private long version;

  protected ProviderProfile() {}

  public ProviderProfile(
      UUID identityAccountId,
      String fullName,
      Set<String> categoryIds,
      String address,
      String imageUrl,
      String description,
      ProviderStatus status,
      Instant now) {
    this.id = UUID.randomUUID();
    this.identityAccountId = identityAccountId;
    this.fullName = fullName;
    this.categories = categoryAssociations(categoryIds, status, now);
    this.address = address;
    this.imageUrl = imageUrl;
    this.description = description;
    this.status = status;
    this.rating = 0;
    this.reviewCount = 0;
    this.suspended = false;
    this.demoFixture = false;
    this.createdAt = now;
  }

  public ProviderProfile(
      UUID identityAccountId,
      String fullName,
      String phoneNumber,
      Set<String> categoryIds,
      String address,
      String imageUrl,
      String description,
      ProviderStatus status,
      Instant now) {
    this(identityAccountId, fullName, categoryIds, address, imageUrl, description, status, now);
    this.phoneNumber = phoneNumber;
  }

  public ProviderProfile(
      UUID id,
      UUID identityAccountId,
      String fullName,
      Set<String> categoryIds,
      String address,
      String imageUrl,
      String description,
      ProviderStatus status,
      double rating,
      int reviewCount,
      boolean demoFixture,
      Instant createdAt) {
    this.id = id;
    this.identityAccountId = identityAccountId;
    this.fullName = fullName;
    this.categories = categoryAssociations(categoryIds, status, createdAt);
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

  public UUID getId() {
    return id;
  }

  public UUID getIdentityAccountId() {
    return identityAccountId;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPhoneNumber() {
    return phoneNumber;
  }

  public Set<String> getCategoryIds() {
    return categories.stream()
        .map(ProviderProfileCategory::getCategoryId)
        .collect(Collectors.toUnmodifiableSet());
  }

  public Set<String> getApprovedCategoryIds() {
    return categories.stream()
        .filter(category -> category.getStatus() == ProviderCategoryStatus.APPROVED)
        .map(ProviderProfileCategory::getCategoryId)
        .collect(Collectors.toUnmodifiableSet());
  }

  public Set<ProviderProfileCategory> getCategories() {
    return Set.copyOf(categories);
  }

  public String getAddress() {
    return address;
  }

  public String getImageUrl() {
    return imageUrl;
  }

  public String getDescription() {
    return description;
  }

  public ProviderStatus getStatus() {
    return status;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }

  public boolean isSuspended() {
    return suspended;
  }

  public double getRating() {
    return rating;
  }

  public int getReviewCount() {
    return reviewCount;
  }

  public boolean isDemoFixture() {
    return demoFixture;
  }

  public long getVersion() {
    return version;
  }

  public void updateProfile(
      String fullName,
      String phoneNumber,
      Set<String> categoryIds,
      String address,
      String imageUrl,
      String description,
      Instant now) {
    this.fullName = fullName;
    this.phoneNumber = phoneNumber;
    this.categories = retainedCategories(categoryIds, now);
    this.address = address;
    this.imageUrl = imageUrl;
    this.description = description;
    this.status = ProviderStatus.PENDING;
    this.rejectionReason = null;
  }

  public void setStatus(ProviderStatus status) {
    this.status = status;
  }

  public void setRejectionReason(String rejectionReason) {
    this.rejectionReason = rejectionReason;
  }

  public void setSuspended(boolean suspended) {
    this.suspended = suspended;
  }

  public void setRatingAndReviewCount(double rating, int reviewCount) {
    this.rating = rating;
    this.reviewCount = reviewCount;
  }

  public ProviderCategoryStatus categoryStatus(String categoryId) {
    return categories.stream()
        .filter(category -> category.getCategoryId().equals(categoryId))
        .map(ProviderProfileCategory::getStatus)
        .findFirst()
        .orElse(null);
  }

  public boolean requestCategory(String categoryId, Instant now) {
    ProviderProfileCategory existing =
        categories.stream()
            .filter(category -> category.getCategoryId().equals(categoryId))
            .findFirst()
            .orElse(null);
    if (existing == null) {
      categories.add(new ProviderProfileCategory(categoryId, ProviderCategoryStatus.PENDING, now));
      return true;
    }
    if (existing.getStatus() != ProviderCategoryStatus.REJECTED) {
      return false;
    }
    existing.requestAgain(now);
    return true;
  }

  public boolean withdrawCategory(String categoryId) {
    return categories.removeIf(
        category ->
            category.getCategoryId().equals(categoryId)
                && category.getStatus() == ProviderCategoryStatus.PENDING);
  }

  public boolean reviewCategory(
      String categoryId, UUID reviewerId, boolean approved, String reason, Instant now) {
    ProviderProfileCategory category =
        categories.stream()
            .filter(item -> item.getCategoryId().equals(categoryId))
            .findFirst()
            .orElse(null);
    if (category == null || category.getStatus() != ProviderCategoryStatus.PENDING) {
      return false;
    }
    if (approved) {
      category.approve(reviewerId, now);
    } else {
      category.reject(reviewerId, reason, now);
    }
    return true;
  }

  public void approvePendingCategories(UUID reviewerId, Instant now) {
    categories.stream()
        .filter(category -> category.getStatus() == ProviderCategoryStatus.PENDING)
        .forEach(category -> category.approve(reviewerId, now));
  }

  // Approved categories stay approved; new, pending or rejected ones wait for review again.
  private Set<ProviderProfileCategory> retainedCategories(Set<String> categoryIds, Instant now) {
    Map<String, ProviderProfileCategory> previous = new HashMap<>();
    if (categories != null) {
      categories.forEach(category -> previous.put(category.getCategoryId(), category));
    }
    Set<ProviderProfileCategory> next = new HashSet<>();
    for (String id : categoryIds) {
      ProviderProfileCategory old = previous.get(id);
      boolean decided = old != null && old.getStatus() == ProviderCategoryStatus.APPROVED;
      next.add(
          decided ? old : new ProviderProfileCategory(id, ProviderCategoryStatus.PENDING, now));
    }
    return next;
  }

  private static Set<ProviderProfileCategory> categoryAssociations(
      Set<String> categoryIds, ProviderStatus profileStatus, Instant now) {
    ProviderCategoryStatus categoryStatus =
        profileStatus == ProviderStatus.APPROVED
            ? ProviderCategoryStatus.APPROVED
            : ProviderCategoryStatus.PENDING;
    Set<ProviderProfileCategory> associations = new HashSet<>();
    categoryIds.forEach(
        id -> associations.add(new ProviderProfileCategory(id, categoryStatus, now)));
    return associations;
  }
}
