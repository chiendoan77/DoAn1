package com.doan1.profile.entity;

import com.doan1.profile.enums.ProfileOutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "profile_outbox_events")
public class ProfileOutboxEvent {
  @Id
  @JdbcTypeCode(SqlTypes.BINARY)
  private UUID id;

  @Column(name = "event_type", nullable = false, length = 64)
  private String eventType;

  @Column(nullable = false, length = 10000)
  private String payload;

  @Column(name = "exchange_name", nullable = false, length = 100)
  private String exchangeName;

  @Column(name = "routing_key", nullable = false, length = 120)
  private String routingKey;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private ProfileOutboxStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "published_at")
  private Instant publishedAt;

  protected ProfileOutboxEvent() {}

  public ProfileOutboxEvent(
      UUID id,
      String eventType,
      String payload,
      String exchangeName,
      String routingKey,
      Instant createdAt) {
    this.id = id;
    this.eventType = eventType;
    this.payload = payload;
    this.exchangeName = exchangeName;
    this.routingKey = routingKey;
    this.status = ProfileOutboxStatus.PENDING;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public String getEventType() {
    return eventType;
  }

  public String getPayload() {
    return payload;
  }

  public String getExchangeName() {
    return exchangeName;
  }

  public String getRoutingKey() {
    return routingKey;
  }

  public ProfileOutboxStatus getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public void markPublished(Instant publishedAt) {
    this.status = ProfileOutboxStatus.PUBLISHED;
    this.publishedAt = publishedAt;
  }
}
