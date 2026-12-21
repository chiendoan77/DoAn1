package com.doan1.events;

import java.time.Instant;
import java.util.UUID;

/** Published by profile-service when an Admin suspends or unsuspends a provider profile. */
public record ProviderSuspensionChangedEvent(
    UUID eventId, String eventType, UUID providerId, boolean suspended, Instant occurredAt) {}
