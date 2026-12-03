package com.doan1.profile.dto.response;

import com.doan1.profile.enums.ProviderCategoryStatus;

import java.time.Instant;
import java.util.UUID;

public record CategoryRequestResponse(
        UUID providerId,
        String providerName,
        UUID identityAccountId,
        String categoryId,
        ProviderCategoryStatus status,
        String rejectionReason,
        Instant requestedAt) {
}
