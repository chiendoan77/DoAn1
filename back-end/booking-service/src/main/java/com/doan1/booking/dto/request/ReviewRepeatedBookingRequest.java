package com.doan1.booking.dto.request;

import com.doan1.booking.enums.BookingReviewDecision;
import jakarta.validation.constraints.NotNull;

public record ReviewRepeatedBookingRequest(@NotNull BookingReviewDecision decision) {
}
