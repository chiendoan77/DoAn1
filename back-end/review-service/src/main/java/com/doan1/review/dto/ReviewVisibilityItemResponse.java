package com.doan1.review.dto;

import java.util.UUID;

/** Internal snapshot row used by profile-service to reconcile provider rating averages. */
public record ReviewVisibilityItemResponse(
    UUID reviewId, UUID targetId, int rating, boolean hidden) {}
