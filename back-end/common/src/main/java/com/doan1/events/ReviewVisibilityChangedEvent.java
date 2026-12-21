package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

public record ReviewVisibilityChangedEvent(
    UUID eventId,
    String eventType,
    UUID reviewId,
    UUID targetId,
    String targetRole,
    int rating,
    boolean hidden,
    Instant occurredAt) {}
