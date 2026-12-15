package com.doan1.booking.dto.response;

public record AdminBookingReviewContext(
    BookingResponse pendingBooking, BookingResponse previousOpenBooking) {}
