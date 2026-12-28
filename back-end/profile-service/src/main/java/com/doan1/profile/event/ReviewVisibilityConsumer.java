package com.doan1.profile.event;

import com.doan1.events.ReviewVisibilityChangedEvent;
import com.doan1.profile.service.ProviderRatingService;
import com.doan1.security.Roles;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReviewVisibilityConsumer {
  private final ProviderRatingService ratings;

  public ReviewVisibilityConsumer(ProviderRatingService ratings) {
    this.ratings = ratings;
  }

  @RabbitListener(queues = "profile.review-visibility")
  @Transactional
  public void receive(ReviewVisibilityChangedEvent event) {
    if (Roles.PROVIDER.equals(event.targetRole())) {
      ratings.applyRating(
          event.reviewId(), event.targetId(), event.rating(), event.hidden(), event.occurredAt());
    }
  }
}
