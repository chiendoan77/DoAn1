package com.doan1.booking.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PaginationUtils;
import com.doan1.booking.client.CatalogClient;
import com.doan1.booking.client.ProfileClient;
import com.doan1.booking.dto.request.CreateBookingRequest;
import com.doan1.booking.dto.response.AdminBookingReviewContext;
import com.doan1.booking.dto.response.BookingResponse;
import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import com.doan1.booking.dto.response.ReviewEligibilityResponse;
import com.doan1.booking.entity.Booking;
import com.doan1.booking.entity.BookingOutboxEvent;
import com.doan1.booking.enums.BookingReviewDecision;
import com.doan1.booking.enums.BookingStatus;
import com.doan1.booking.mapper.BookingMapper;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import com.doan1.booking.repository.BookingRepository;
import com.doan1.events.BookingCancelledEvent;
import com.doan1.events.BookingCompletedEvent;
import com.doan1.security.Roles;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingServiceImpl implements BookingService {
  private final BookingRepository bookings;
  private final ProfileClient profiles;
  private final CatalogClient catalog;
  private final BookingOutboxEventRepository outbox;
  private final ObjectMapper objectMapper;
  private final BookingCreationLockManager creationLocks;
  private final Clock clock;

  public BookingServiceImpl(
      BookingRepository bookings,
      ProfileClient profiles,
      CatalogClient catalog,
      BookingOutboxEventRepository outbox,
      ObjectMapper objectMapper,
      BookingCreationLockManager creationLocks,
      Clock clock) {
    this.bookings = bookings;
    this.profiles = profiles;
    this.catalog = catalog;
    this.outbox = outbox;
    this.objectMapper = objectMapper;
    this.creationLocks = creationLocks;
    this.clock = clock;
  }

  @Override
  @Transactional
  public BookingResponse create(
      UUID customerAccountId, String customerName, CreateBookingRequest input) {
    PackageDetailsResponse servicePackage = catalog.getApprovedPackage(input.packageId());
    ProviderDetailsResponse provider =
        profiles.getApprovedProvider(servicePackage.categoryId(), servicePackage.providerId());
    if (provider.categoryIds() == null
        || !provider.categoryIds().contains(servicePackage.categoryId())
        || !"APPROVED".equals(provider.status())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Nhà cung cấp không phục vụ danh mục của gói.");
    }

    // The second open booking is held for Admin review; a third is rejected.
    creationLocks.lockCustomerCategory(customerAccountId, servicePackage.categoryId());
    if (bookings.existsByCustomerAccountIdAndPackageIdAndScheduledAtAndStatusIn(
        customerAccountId,
        input.packageId(),
        input.scheduledAt(),
        List.of(
            BookingStatus.REQUESTED, BookingStatus.PENDING_ADMIN_REVIEW, BookingStatus.ACCEPTED))) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Bạn đã có yêu cầu đặt lịch trùng gói và thời gian.");
    }
    long openBookingCount =
        bookings.countOpenBookingsByCategory(customerAccountId, servicePackage.categoryId());
    if (openBookingCount >= 2) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT,
          "Bạn đã có 2 lịch hẹn đang mở trong danh mục này. Vui lòng hoàn thành hoặc hủy bớt trước khi đặt lịch mới.",
          ErrorCode.BOOKING_QUOTA_EXCEEDED);
    }

    // FR-BK-04: Check slot overlap for provider [scheduledAt, endAt)
    int duration = servicePackage.durationMinutes() > 0 ? servicePackage.durationMinutes() : 60;
    OffsetDateTime newEnd = input.scheduledAt().plusMinutes(duration);
    creationLocks.lockProviderSchedule(provider.identityAccountId());
    if (bookings.countOverlappingBookings(provider.identityAccountId(), input.scheduledAt(), newEnd)
        > 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Nhà cung cấp đã có lịch hẹn khác trong khung giờ này.");
    }

    String categoryName = catalog.getCategoryName(servicePackage.categoryId());
    Booking booking =
        new Booking(
            customerAccountId,
            provider.id(),
            provider.identityAccountId(),
            customerName,
            provider.fullName(),
            servicePackage.categoryId(),
            categoryName,
            servicePackage.id(),
            servicePackage.name(),
            servicePackage.price(),
            servicePackage.durationMinutes(),
            input.scheduledAt(),
            input.address().trim(),
            input.description().trim(),
            clock.instant());
    if (openBookingCount == 1) {
      booking.setStatus(BookingStatus.PENDING_ADMIN_REVIEW);
    }
    booking = bookings.save(booking);
    return BookingMapper.toResponse(booking);
  }

  @Override
  @Transactional(readOnly = true)
  public List<BookingResponse> history(UUID accountId, String role) {
    return history(accountId, role, 0, 20);
  }

  @Override
  @Transactional(readOnly = true)
  public List<BookingResponse> history(UUID accountId, String role, int page, int size) {
    int safePage = PaginationUtils.safePage(page);
    int safeSize = PaginationUtils.safeSize(size);
    if (Roles.CUSTOMER.equals(role)) {
      return BookingMapper.toResponses(
          bookings
              .findByCustomerAccountIdOrderByCreatedAtDesc(
                  accountId, PageRequest.of(safePage, safeSize))
              .getContent());
    }
    if (Roles.PROVIDER.equals(role)) {
      return BookingMapper.toResponses(
          bookings
              .findByProviderAccountIdOrderByCreatedAtDesc(
                  accountId, PageRequest.of(safePage, safeSize))
              .getContent());
    }
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem lịch sử này.");
  }

  @Override
  @Transactional(readOnly = true)
  public List<BookingResponse> adminBookings(BookingStatus status, int page, int size) {
    PageRequest pageRequest =
        PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size));
    if (status != null) {
      return BookingMapper.toResponses(
          bookings.findByStatusOrderByCreatedAtDesc(status, pageRequest).getContent());
    }
    return BookingMapper.toResponses(
        bookings.findAllByOrderByCreatedAtDesc(pageRequest).getContent());
  }

  @Override
  @Transactional
  public BookingResponse reviewRepeatedBooking(
      UUID adminAccountId, UUID bookingId, BookingReviewDecision decision) {
    Booking booking =
        bookings
            .findById(bookingId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (booking.getStatus() != BookingStatus.PENDING_ADMIN_REVIEW) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Lịch hẹn này không chờ Admin duyệt.", ErrorCode.INVALID_STATE);
    }
    booking.setStatus(
        switch (decision) {
          case APPROVE -> BookingStatus.REQUESTED;
          case REJECT -> BookingStatus.REJECTED;
        });
    booking.markAdminReviewed(adminAccountId, clock.instant());
    return BookingMapper.toResponse(booking);
  }

  @Override
  @Transactional(readOnly = true)
  public AdminBookingReviewContext adminBookingReviewContext(UUID bookingId) {
    Booking pendingBooking =
        bookings
            .findById(bookingId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (pendingBooking.getStatus() != BookingStatus.PENDING_ADMIN_REVIEW) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Lịch hẹn này không chờ Admin duyệt.", ErrorCode.INVALID_STATE);
    }
    Booking previousBooking =
        bookings
            .findFirstByCustomerAccountIdAndCategoryIdAndIdNotAndStatusInOrderByCreatedAtDesc(
                pendingBooking.getCustomerAccountId(),
                pendingBooking.getCategoryId(),
                pendingBooking.getId(),
                List.of(
                    BookingStatus.REQUESTED,
                    BookingStatus.PENDING_ADMIN_REVIEW,
                    BookingStatus.ACCEPTED))
            .orElse(null);
    return new AdminBookingReviewContext(
        BookingMapper.toResponse(pendingBooking),
        previousBooking == null ? null : BookingMapper.toResponse(previousBooking));
  }

  @Override
  @Transactional
  public BookingResponse updateStatus(
      UUID providerAccountId, UUID bookingId, BookingStatus status) {
    Booking booking =
        bookings
            .findById(bookingId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (!booking.getProviderAccountId().equals(providerAccountId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Bạn không được cập nhật lịch hẹn này.");
    }
    boolean validTransition =
        switch (booking.getStatus()) {
          case REQUESTED -> status == BookingStatus.ACCEPTED || status == BookingStatus.REJECTED;
          case ACCEPTED -> status == BookingStatus.COMPLETED;
          case PENDING_ADMIN_REVIEW, REJECTED, COMPLETED, CANCELLED -> false;
        };
    if (!validTransition) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Không thể chuyển trạng thái lịch hẹn này.");
    }
    booking.setStatus(status);
    if (status == BookingStatus.COMPLETED) {
      writeCompletedEvent(booking);
    }
    return BookingMapper.toResponse(booking);
  }

  @Override
  @Transactional
  public BookingResponse cancel(
      UUID callerAccountId, String callerRole, UUID bookingId, String reason) {
    Booking booking =
        bookings
            .findById(bookingId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn."));
    boolean isCustomer = booking.getCustomerAccountId().equals(callerAccountId);
    boolean isProvider = booking.getProviderAccountId().equals(callerAccountId);
    boolean isAdmin = Roles.ADMIN.equals(callerRole);
    if (!isCustomer && !isProvider && !isAdmin) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Bạn không có quyền hủy lịch hẹn này.");
    }
    if (booking.getStatus() != BookingStatus.REQUESTED
        && booking.getStatus() != BookingStatus.PENDING_ADMIN_REVIEW
        && booking.getStatus() != BookingStatus.ACCEPTED) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Chỉ có thể hủy lịch hẹn đang ở trạng thái chờ duyệt hoặc đã xác nhận.");
    }
    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelReason(reason != null && !reason.isBlank() ? reason.trim() : null);

    String cancelledBy = isCustomer ? Roles.CUSTOMER : isProvider ? Roles.PROVIDER : Roles.ADMIN;
    writeCancelledEvent(booking, cancelledBy, booking.getCancelReason());
    return BookingMapper.toResponse(booking);
  }

  private void writeCancelledEvent(Booking booking, String cancelledByRole, String reason) {
    UUID eventId = UUID.randomUUID();
    Instant now = clock.instant();
    try {
      String payload =
          objectMapper.writeValueAsString(
              new BookingCancelledEvent(
                  eventId,
                  "BookingCancelled",
                  booking.getId(),
                  booking.getCustomerAccountId(),
                  booking.getProviderAccountId(),
                  cancelledByRole,
                  reason,
                  now));
      outbox.save(
          new BookingOutboxEvent(
              eventId, booking.getId(), "BookingCancelled", "booking.cancelled", payload, now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize BookingCancelled event.", exception);
    }
  }

  private void writeCompletedEvent(Booking booking) {
    UUID eventId = UUID.randomUUID();
    try {
      String payload =
          objectMapper.writeValueAsString(
              new BookingCompletedEvent(
                  eventId,
                  "BookingCompleted",
                  booking.getId(),
                  booking.getCustomerAccountId(),
                  booking.getProviderAccountId(),
                  booking.getCustomerName(),
                  booking.getProviderName(),
                  booking.getPackageName()));
      outbox.save(
          new BookingOutboxEvent(
              eventId, booking.getId(), "BookingCompleted", payload, clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize BookingCompleted event.", exception);
    }
  }

  @Override
  @Transactional(readOnly = true)
  public ReviewEligibilityResponse reviewEligibility(
      UUID bookingId, UUID reviewerAccountId, String reviewerRole) {
    Booking booking =
        bookings
            .findById(bookingId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found."));
    if (booking.getStatus() != BookingStatus.COMPLETED) {
      return new ReviewEligibilityResponse(false, null, null);
    }
    if (Roles.CUSTOMER.equals(reviewerRole)
        && booking.getCustomerAccountId().equals(reviewerAccountId)) {
      return new ReviewEligibilityResponse(true, booking.getProviderProfileId(), Roles.PROVIDER);
    }
    if (Roles.PROVIDER.equals(reviewerRole)
        && booking.getProviderAccountId().equals(reviewerAccountId)) {
      return new ReviewEligibilityResponse(true, booking.getCustomerAccountId(), Roles.CUSTOMER);
    }
    return new ReviewEligibilityResponse(false, null, null);
  }
}
