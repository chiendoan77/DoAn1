package com.doan1.profile.event;

import java.util.UUID;

public record ProviderDecisionEvent(
        UUID eventId,
        String eventType,
        UUID providerProfileId,
        UUID identityAccountId,
        String reason,
        String categoryId
) {}
