package com.doan1.review.port;

import com.doan1.review.dto.ReviewEligibility;
import java.util.UUID;

public interface BookingEligibility {
  ReviewEligibility check(UUID bookingId, UUID accountId, String role);
}
