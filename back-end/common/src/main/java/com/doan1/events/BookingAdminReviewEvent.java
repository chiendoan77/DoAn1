package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

/** Only the review transition and its reference belong in the shared Admin inbox. */
public record BookingAdminReviewEvent(
    UUID eventId, String eventType, UUID bookingId, String status, Instant occurredAt) {}
