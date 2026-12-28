package com.doan1.booking.service;

import com.doan1.booking.dto.request.CreateBookingRequest;
import com.doan1.booking.dto.response.AdminBookingReviewContext;
import com.doan1.booking.dto.response.BookingResponse;
import com.doan1.booking.dto.response.ReviewEligibilityResponse;
import com.doan1.booking.enums.BookingReviewDecision;
import com.doan1.booking.enums.BookingStatus;
import java.util.List;
import java.util.UUID;

public interface BookingService {
  BookingResponse create(UUID customerAccountId, String customerName, CreateBookingRequest input);

  List<BookingResponse> history(UUID accountId, String role);

  List<BookingResponse> history(UUID accountId, String role, int page, int size);

  BookingResponse updateStatus(UUID providerAccountId, UUID bookingId, BookingStatus status);

  BookingResponse cancel(UUID callerAccountId, String callerRole, UUID bookingId, String reason);

  List<BookingResponse> adminBookings(BookingStatus status, int page, int size);

  long pendingAdminCount();

  BookingResponse reviewRepeatedBooking(
      UUID adminAccountId, UUID bookingId, BookingReviewDecision decision);

  AdminBookingReviewContext adminBookingReviewContext(UUID bookingId);

  ReviewEligibilityResponse reviewEligibility(
      UUID bookingId, UUID reviewerAccountId, String reviewerRole);
}
