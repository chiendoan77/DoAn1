package com.doan1.catalog.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CategoryActiveRequest(
        @NotNull Boolean active,
        @Size(max = 1000) String reason) {
}
