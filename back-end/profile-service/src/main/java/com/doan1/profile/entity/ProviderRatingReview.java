package com.doan1.profile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "provider_rating_reviews")
public class ProviderRatingReview {
  @Id
  @Column(name = "review_id")
  private UUID reviewId;

  @Column(name = "provider_id", nullable = false)
  private UUID providerId;

  @Column(nullable = false)
  private int rating;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(nullable = false)
  private boolean hidden;

  @Column(name = "last_event_at")
  private Instant lastEventAt;

  protected ProviderRatingReview() {}

  public ProviderRatingReview(UUID reviewId, UUID providerId, int rating, Instant createdAt) {
    this.reviewId = reviewId;
    this.providerId = providerId;
    this.rating = rating;
    this.createdAt = createdAt;
  }

  public UUID getReviewId() {
    return reviewId;
  }

  public UUID getProviderId() {
    return providerId;
  }

  public int getRating() {
    return rating;
  }

  public boolean isHidden() {
    return hidden;
  }

  public boolean apply(int rating, boolean hidden, Instant occurredAt) {
    // Match MySQL TIMESTAMP(6) precision. On a tie, hiding takes precedence.
    Instant version = occurredAt.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    if (lastEventAt != null
        && (version.isBefore(lastEventAt)
            || (version.equals(lastEventAt) && (this.hidden || !hidden)))) return false;
    this.rating = rating;
    this.hidden = hidden;
    this.lastEventAt = version;
    return true;
  }
}
