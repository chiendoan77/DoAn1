package com.doan1.notification.event;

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
