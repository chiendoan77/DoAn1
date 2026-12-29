package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

public record PackageEvent(
    UUID eventId,
    String eventType,
    UUID packageId,
    UUID providerId,
    UUID providerAccountId,
    UUID adminId,
    String reason,
    Instant occurredAt) {}
