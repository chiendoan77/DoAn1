package com.doan1.profile.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public record AdminCreateProviderRequest(
        @NotNull UUID identityAccountId,
        @NotBlank @Size(max = 120) String fullName,
        @NotEmpty Set<@NotBlank @Size(max = 40) String> categoryIds,
        @NotBlank @Size(max = 500) String address,
        @NotBlank @Size(max = 2048) String imageUrl,
        @NotBlank @Size(max = 1000) String description
) {
}
