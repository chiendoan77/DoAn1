package com.doan1.profile.service;

import com.doan1.api.PageResponse;
import com.doan1.profile.client.ReviewVisibilityClient;
import com.doan1.profile.client.ReviewVisibilityClient.ReviewVisibilityItem;
import com.doan1.profile.dto.response.RatingReconciliationResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * One-off catch-up after deploying the visibility and suspension events:
 * 1) re-applies review visibility from review-service to provider rating averages, for reviews
 *    hidden before the event existed;
 * 2) re-emits suspension state so catalog-service knows which providers are already suspended.
 * Both steps are idempotent, so the job can be re-run safely.
 */
@Service
public class RatingReconciliationService {
  private static final int PAGE_SIZE = 200;

  private final ReviewVisibilityClient reviews;
  private final ProfileService profiles;

  public RatingReconciliationService(ReviewVisibilityClient reviews, ProfileService profiles) {
    this.reviews = reviews;
    this.profiles = profiles;
  }

  // Deliberately not @Transactional: each review is applied in its own transaction, so one
  // provider without a profile does not roll back the rest.
  public RatingReconciliationResponse reconcile() {
    int processed = 0;
    int skipped = 0;
    int page = 0;
    while (true) {
      PageResponse<ReviewVisibilityItem> batch = reviews.providerVisibility(page, PAGE_SIZE);
      for (ReviewVisibilityItem item : batch.content()) {
        try {
          profiles.setRatingReviewVisibility(
              item.reviewId(), item.targetId(), item.rating(), item.hidden());
          processed++;
        } catch (ResponseStatusException missingProvider) {
          skipped++;
        }
      }
      if (batch.content().isEmpty() || page + 1 >= batch.totalPages()) {
        break;
      }
      page++;
    }
    int republished = profiles.republishSuspensionState();
    return new RatingReconciliationResponse(processed, skipped, republished);
  }
}
