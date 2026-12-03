package com.doan1.profile.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProviderCategoryDecisionRequest(
        @NotNull Decision decision,
        @Size(max = 500) String reason) {
    public enum Decision {
        APPROVE,
        REJECT
    }
}
