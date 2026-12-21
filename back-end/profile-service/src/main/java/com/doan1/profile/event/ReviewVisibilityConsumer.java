package com.doan1.profile.event;

import com.doan1.events.ReviewVisibilityChangedEvent;
import com.doan1.profile.service.ProfileService;
import com.doan1.security.Roles;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReviewVisibilityConsumer {
  private final ProfileService profiles;

  public ReviewVisibilityConsumer(ProfileService profiles) {
    this.profiles = profiles;
  }

  @RabbitListener(queues = "profile.review-visibility")
  @Transactional
  public void receive(ReviewVisibilityChangedEvent event) {
    if (Roles.PROVIDER.equals(event.targetRole())) {
      profiles.setRatingReviewVisibility(
          event.reviewId(), event.targetId(), event.rating(), event.hidden());
    }
  }
}
