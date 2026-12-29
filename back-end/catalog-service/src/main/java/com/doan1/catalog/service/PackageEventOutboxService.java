package com.doan1.catalog.service;

import com.doan1.catalog.entity.OutboxEvent;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.repository.OutboxEventRepository;
import com.doan1.events.PackageEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PackageEventOutboxService {
  private final OutboxEventRepository outbox;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public PackageEventOutboxService(
      OutboxEventRepository outbox, ObjectMapper objectMapper, Clock clock) {
    this.outbox = outbox;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  public void enqueue(
      String eventType, ServicePackage servicePackage, UUID adminId, String reason) {
    UUID eventId = UUID.randomUUID();
    Instant now = clock.instant();
    PackageEvent payload =
        new PackageEvent(
            eventId,
            eventType,
            servicePackage.getId(),
            servicePackage.getProviderId(),
            servicePackage.getOwnerAccountId(),
            adminId,
            reason,
            now);
    try {
      outbox.save(
          new OutboxEvent(
              eventId,
              servicePackage.getId(),
              eventType,
              objectMapper.writeValueAsString(payload),
              "doan1.events",
              routingKey(eventType),
              now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize the catalog outbox event.", exception);
    }
  }

  private String routingKey(String eventType) {
    String eventName = eventType.substring("Package".length()).toLowerCase(java.util.Locale.ROOT);
    return "catalog.package." + eventName;
  }
}
