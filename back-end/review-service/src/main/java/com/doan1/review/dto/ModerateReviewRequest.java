package com.doan1.review.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ModerateReviewRequest(@NotNull Boolean hidden, @Size(max = 500) String reason) {}
