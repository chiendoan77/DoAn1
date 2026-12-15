package com.doan1.booking.dto.response;

import java.util.UUID;

public record ReviewEligibilityResponse(boolean eligible, UUID targetId, String targetRole) {}
