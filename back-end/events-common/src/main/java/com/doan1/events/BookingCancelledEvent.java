package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

public record BookingCancelledEvent(
        UUID eventId,
        String eventType,
        UUID bookingId,
        UUID customerAccountId,
        UUID providerAccountId,
        String cancelledByRole,
        String reason,
        Instant cancelledAt
) {}
