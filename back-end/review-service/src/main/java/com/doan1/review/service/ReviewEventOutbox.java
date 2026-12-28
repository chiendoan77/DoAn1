package com.doan1.review.service;

import com.doan1.events.ReviewSubmittedEvent;
import com.doan1.events.ReviewVisibilityChangedEvent;
import com.doan1.review.entity.Review;
import com.doan1.review.entity.ReviewOutboxEvent;
import com.doan1.review.repository.ReviewOutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ReviewEventOutbox {
  private final ReviewOutboxEventRepository outbox;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public ReviewEventOutbox(
      ReviewOutboxEventRepository outbox, ObjectMapper objectMapper, Clock clock) {
    this.outbox = outbox;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  void publishSubmitted(Review review, Instant now) {
    try {
      UUID eventId = UUID.randomUUID();
      outbox.save(
          new ReviewOutboxEvent(
              eventId,
              review.getId(),
              "ReviewSubmitted",
              objectMapper.writeValueAsString(
                  new ReviewSubmittedEvent(
                      eventId,
                      "ReviewSubmitted",
                      review.getId(),
                      review.getTargetId(),
                      review.getTargetRole(),
                      review.getRating(),
                      now)),
              clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize ReviewSubmitted event.", exception);
    }
  }

  void publishVisibilityChange(Review review) {
    Instant now = clock.instant();
    try {
      UUID eventId = UUID.randomUUID();
      outbox.save(
          new ReviewOutboxEvent(
              eventId,
              review.getId(),
              "ReviewVisibilityChanged",
              objectMapper.writeValueAsString(
                  new ReviewVisibilityChangedEvent(
                      eventId,
                      "ReviewVisibilityChanged",
                      review.getId(),
                      review.getTargetId(),
                      review.getTargetRole(),
                      review.getRating(),
                      review.isHidden(),
                      now)),
              now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(
          "Could not serialize ReviewVisibilityChanged event.", exception);
    }
  }
}
