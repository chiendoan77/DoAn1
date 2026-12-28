package com.doan1.review.service;

import com.doan1.review.entity.Review;
import com.doan1.review.repository.ReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewSubmissionWriter {
  private final ReviewRepository reviews;
  private final ReviewEventOutbox events;

  public ReviewSubmissionWriter(ReviewRepository reviews, ReviewEventOutbox events) {
    this.reviews = reviews;
    this.events = events;
  }

  @Transactional
  public Review save(Review review) {
    Review saved = reviews.save(review);
    events.publishSubmitted(saved, saved.getCreatedAt());
    return saved;
  }
}
