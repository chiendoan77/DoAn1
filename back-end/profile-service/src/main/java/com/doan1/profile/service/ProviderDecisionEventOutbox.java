package com.doan1.profile.service;

import com.doan1.events.ProviderDecisionEvent;
import com.doan1.events.ProviderSuspensionChangedEvent;
import com.doan1.profile.entity.ProfileOutboxEvent;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProviderDecisionEventOutbox {
  private final ProfileOutboxEventRepository events;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public ProviderDecisionEventOutbox(
      ProfileOutboxEventRepository events, ObjectMapper objectMapper, Clock clock) {
    this.events = events;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  public UUID enqueueProviderDecision(
      String eventType, UUID providerId, UUID accountId, String reason) {
    String decision =
        switch (eventType) {
          case "ProviderSubmitted" -> "submitted";
          case "ProviderApproved" -> "approved";
          case "ProviderRejected" -> "rejected";
          default ->
              throw new IllegalArgumentException(
                  "Unsupported provider decision event: " + eventType);
        };
    return enqueue(eventType, providerId, accountId, reason, null, "profile.provider." + decision);
  }

  public UUID enqueueCategoryDecision(
      String eventType, UUID providerId, UUID accountId, String categoryId, String reason) {
    String decision =
        switch (eventType) {
          case "ProviderCategoryRequested" -> "requested";
          case "ProviderCategoryWithdrawn" -> "withdrawn";
          case "ProviderCategoryApproved" -> "approved";
          case "ProviderCategoryRejected" -> "rejected";
          default ->
              throw new IllegalArgumentException(
                  "Unsupported provider category event: " + eventType);
        };
    return enqueue(
        eventType,
        providerId,
        accountId,
        reason,
        categoryId,
        "profile.provider.category." + decision);
  }

  public UUID enqueueSuspensionChanged(UUID providerId, boolean suspended) {
    UUID eventId = UUID.randomUUID();
    String eventType = suspended ? "ProviderSuspended" : "ProviderUnsuspended";
    Instant now = clock.instant();
    ProviderSuspensionChangedEvent event =
        new ProviderSuspensionChangedEvent(eventId, eventType, providerId, suspended, now);
    try {
      events.save(
          new ProfileOutboxEvent(
              eventId,
              eventType,
              objectMapper.writeValueAsString(event),
              "doan1.events",
              "profile.provider.suspension",
              now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(
          "Could not serialize the provider suspension event.", exception);
    }
    return eventId;
  }

  private UUID enqueue(
      String eventType,
      UUID providerId,
      UUID accountId,
      String reason,
      String categoryId,
      String routingKey) {
    UUID eventId = UUID.randomUUID();
    ProviderDecisionEvent event =
        new ProviderDecisionEvent(eventId, eventType, providerId, accountId, reason, categoryId);
    try {
      events.save(
          new ProfileOutboxEvent(
              eventId,
              eventType,
              objectMapper.writeValueAsString(event),
              "doan1.events",
              routingKey,
              clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(
          "Could not serialize the provider decision event.", exception);
    }
    return eventId;
  }
}
