package com.doan1.profile.dto.response;

public record RatingReconciliationResponse(
    int ratingsProcessed, int ratingsSkippedMissingProvider, int suspensionsRepublished) {}
