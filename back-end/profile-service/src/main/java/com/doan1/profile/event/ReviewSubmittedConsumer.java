package com.doan1.profile.event;

import com.doan1.events.ReviewSubmittedEvent;
import com.doan1.profile.service.ProviderRatingService;
import com.doan1.security.Roles;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReviewSubmittedConsumer {
  private final ProviderRatingService ratings;

  public ReviewSubmittedConsumer(ProviderRatingService ratings) {
    this.ratings = ratings;
  }

  @RabbitListener(queues = "profile.reviews")
  @Transactional
  public void receive(ReviewSubmittedEvent event) {
    if (Roles.PROVIDER.equals(event.targetRole())) {
      ratings.applyRating(
          event.reviewId(), event.targetId(), event.rating(), false, event.occurredAt());
    }
  }
}
