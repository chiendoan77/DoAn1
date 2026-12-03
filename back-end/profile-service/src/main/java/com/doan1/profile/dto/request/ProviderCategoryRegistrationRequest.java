package com.doan1.profile.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ProviderCategoryRegistrationRequest(
        @NotEmpty List<@NotBlank @Size(max = 40) String> categoryIds) {
}
