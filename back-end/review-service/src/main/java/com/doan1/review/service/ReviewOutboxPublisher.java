package com.doan1.review.service;

import com.doan1.outbox.AbstractOutboxPublisher;
import com.doan1.review.entity.ReviewOutboxEvent;
import com.doan1.review.repository.ReviewOutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReviewOutboxPublisher extends AbstractOutboxPublisher<ReviewOutboxEvent> {
  private final ReviewOutboxEventRepository events;

  public ReviewOutboxPublisher(
      ReviewOutboxEventRepository events, RabbitTemplate rabbit, Clock clock) {
    super(rabbit, clock, "Review");
    this.events = events;
  }

  @Override
  @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
  public void publishPending() {
    super.publishPending();
  }

  @Override
  protected List<ReviewOutboxEvent> findPendingEvents() {
    return events.findTop50ByStatusOrderByCreatedAtAsc("PENDING");
  }

  @Override
  protected UUID eventId(ReviewOutboxEvent event) {
    return event.getId();
  }

  @Override
  protected String exchangeName(ReviewOutboxEvent event) {
    return "doan1.events";
  }

  @Override
  protected String routingKey(ReviewOutboxEvent event) {
    return "ReviewVisibilityChanged".equals(event.getEventType())
        ? "review.visibility"
        : "review.submitted";
  }

  @Override
  protected String payload(ReviewOutboxEvent event) {
    return event.getPayload();
  }

  @Override
  protected Optional<ReviewOutboxEvent> findById(UUID id) {
    return events.findById(id);
  }

  @Override
  protected void markPublished(ReviewOutboxEvent event, Instant publishedAt) {
    event.markPublished(publishedAt);
  }

  @Override
  protected void save(ReviewOutboxEvent event) {
    events.save(event);
  }
}
