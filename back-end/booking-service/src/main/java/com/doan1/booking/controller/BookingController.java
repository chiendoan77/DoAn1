package com.doan1.booking.controller;

import com.doan1.booking.dto.request.CreateBookingRequest;
import com.doan1.booking.dto.request.UpdateBookingStatusRequest;
import com.doan1.booking.dto.response.BookingResponse;
import com.doan1.booking.dto.response.AdminBookingReviewContext;
import com.doan1.security.JwtPrincipalService;
import com.doan1.booking.service.BookingService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api")
public class BookingController {
    private final BookingService bookings;
    private final JwtPrincipalService principals;

    public BookingController(BookingService bookings, JwtPrincipalService principals) {
        this.bookings = bookings;
        this.principals = principals;
    }

    @PostMapping("/bookings")
    public BookingResponse create(HttpServletRequest request, @Valid @RequestBody CreateBookingRequest input) {
        JwtPrincipalService.Principal customer = principals.requireRole(request, "CUSTOMER");
        return bookings.create(customer.accountId(), customer.fullName(), input);
    }

    @GetMapping("/bookings/mine")
    public List<BookingResponse> history(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        JwtPrincipalService.Principal principal = principals.authenticate(request);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        return bookings.history(principal.accountId(), principal.role(), safePage, safeSize);
    }

    @PatchMapping("/provider/bookings/{bookingId}/status")
    public BookingResponse updateStatus(
            HttpServletRequest request,
            @PathVariable UUID bookingId,
            @Valid @RequestBody UpdateBookingStatusRequest input) {
        JwtPrincipalService.Principal provider = principals.requireRole(request, "PROVIDER");
        return bookings.updateStatus(provider.accountId(), bookingId, input.status());
    }

    @PatchMapping("/bookings/{bookingId}/cancel")
    public BookingResponse cancel(
            HttpServletRequest request,
            @PathVariable UUID bookingId,
            @Valid @RequestBody(required = false) com.doan1.booking.dto.request.CancelBookingRequest input) {
        JwtPrincipalService.Principal principal = principals.authenticate(request);
        String reason = input != null ? input.reason() : null;
        return bookings.cancel(principal.accountId(), principal.role(), bookingId, reason);
    }

    @GetMapping("/admin/bookings")
    public List<BookingResponse> adminBookings(
            HttpServletRequest request,
            @RequestParam(required = false) com.doan1.booking.enums.BookingStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        principals.requireRole(request, "ADMIN");
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        return bookings.adminBookings(status, safePage, safeSize);
    }

    @PatchMapping("/admin/bookings/{bookingId}/review")
    public BookingResponse reviewRepeatedBooking(
            HttpServletRequest request,
            @PathVariable UUID bookingId,
            @Valid @RequestBody com.doan1.booking.dto.request.ReviewRepeatedBookingRequest input) {
        JwtPrincipalService.Principal admin = principals.requireRole(request, "ADMIN");
        return bookings.reviewRepeatedBooking(admin.accountId(), bookingId, input.decision());
    }

    @GetMapping("/admin/bookings/{bookingId}/review-context")
    public AdminBookingReviewContext adminBookingReviewContext(
            HttpServletRequest request,
            @PathVariable UUID bookingId) {
        principals.requireRole(request, "ADMIN");
        return bookings.adminBookingReviewContext(bookingId);
    }
}
