package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

public record ReviewSubmittedEvent(
        UUID eventId,
        String eventType,
        UUID reviewId,
        UUID targetId,
        String targetRole,
        int rating,
        Instant occurredAt) {
}
