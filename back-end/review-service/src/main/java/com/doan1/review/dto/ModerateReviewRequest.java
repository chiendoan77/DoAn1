package com.doan1.review.dto;

import jakarta.validation.constraints.Size;

public record ModerateReviewRequest(
        boolean hidden,
        @Size(max = 500) String reason
) {
}
