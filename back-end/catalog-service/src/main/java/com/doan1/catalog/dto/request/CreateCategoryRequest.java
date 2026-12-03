package com.doan1.catalog.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank @Size(min = 3, max = 40) @Pattern(regexp = "[a-z0-9-]+") String id,
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 1000) String description,
        @NotBlank @Size(max = 64) String icon,
        @NotNull @Min(0) Integer displayOrder) {
}
