package com.doan1.review.dto;

import java.time.Instant;
import java.util.UUID;

// Visible review data for anonymous readers: no reviewer account or booking identifiers.
public record PublicReviewResponse(
    UUID id,
    String reviewerRole,
    String targetRole,
    int rating,
    String comment,
    Instant updatedAt,
    Instant createdAt) {}
