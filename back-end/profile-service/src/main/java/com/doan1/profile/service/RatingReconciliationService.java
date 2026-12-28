package com.doan1.profile.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.profile.dto.response.RatingReconciliationResponse;
import com.doan1.profile.port.ReviewVisibilitySource;
import com.doan1.profile.port.ReviewVisibilitySource.ReviewVisibilityItem;
import org.springframework.stereotype.Service;

/**
 * One-off catch-up after deploying the visibility and suspension events: 1) re-applies review
 * visibility from review-service to provider rating averages, for reviews hidden before the event
 * existed; 2) re-emits suspension state so catalog-service knows which providers are already
 * suspended. Both steps are idempotent, so the job can be re-run safely.
 */
@Service
public class RatingReconciliationService {
  private static final int PAGE_SIZE = 200;

  private final ReviewVisibilitySource reviews;
  private final ProviderAdministrationService administration;
  private final ProviderRatingService ratings;
  private final java.time.Clock clock;

  public RatingReconciliationService(
      ReviewVisibilitySource reviews,
      ProviderAdministrationService administration,
      ProviderRatingService ratings,
      java.time.Clock clock) {
    this.ratings = ratings;
    this.clock = clock;
    this.reviews = reviews;
    this.administration = administration;
  }

  // Deliberately not @Transactional: each review is applied in its own transaction, so one
  // provider without a profile does not roll back the rest.
  public RatingReconciliationResponse reconcile() {
    int processed = 0;
    int skipped = 0;
    int page = 0;
    while (true) {
      var snapshotAt = clock.instant();
      PageResponse<ReviewVisibilityItem> batch = reviews.providerVisibility(page, PAGE_SIZE);
      for (ReviewVisibilityItem item : batch.content()) {
        try {
          ratings.applyRating(
              item.reviewId(), item.targetId(), item.rating(), item.hidden(), snapshotAt);
          processed++;
        } catch (BusinessException missingProvider) {
          if (missingProvider.code() != ErrorCode.NOT_FOUND) throw missingProvider;
          skipped++;
        }
      }
      if (batch.content().isEmpty() || page + 1 >= batch.totalPages()) {
        break;
      }
      page++;
    }
    int republished = administration.republishSuspensionState();
    return new RatingReconciliationResponse(processed, skipped, republished);
  }
}
