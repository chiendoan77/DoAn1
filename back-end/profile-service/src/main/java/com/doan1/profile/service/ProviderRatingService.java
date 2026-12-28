package com.doan1.profile.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.entity.ProviderRatingReview;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.profile.repository.ProviderRatingReviewRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderRatingService {
  private final ProviderProfileRepository providers;
  private final ProviderRatingReviewRepository ratingReviews;
  private final Clock clock;

  public ProviderRatingService(
      ProviderProfileRepository providers,
      ProviderRatingReviewRepository ratingReviews,
      Clock clock) {
    this.providers = providers;
    this.ratingReviews = ratingReviews;
    this.clock = clock;
  }

  @Transactional
  public void applyRating(
      UUID reviewId, UUID providerId, int rating, boolean hidden, Instant occurredAt) {
    ProviderProfile profile =
        providers
            .findByIdForUpdate(providerId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ nhà cung cấp."));
    ProviderRatingReview row = ratingReviews.findById(reviewId).orElse(null);
    int before = row == null || row.isHidden() ? 0 : row.getRating();
    if (row == null) row = new ProviderRatingReview(reviewId, providerId, rating, clock.instant());
    if (!row.apply(rating, hidden, occurredAt)) return;
    // Retain hidden rows so delayed messages cannot resurrect their contribution.
    ratingReviews.save(row);
    int after = hidden ? 0 : rating;
    if (before == after) return;
    int count = profile.getReviewCount();
    int next = count - (before == 0 ? 0 : 1) + (after == 0 ? 0 : 1);
    if (next <= 0) profile.setRatingAndReviewCount(0.0, 0);
    else
      profile.setRatingAndReviewCount((profile.getRating() * count - before + after) / next, next);
  }
}
