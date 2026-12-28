package com.doan1.booking.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PaginationUtils;
import com.doan1.booking.dto.request.CreateBookingRequest;
import com.doan1.booking.dto.response.AdminBookingReviewContext;
import com.doan1.booking.dto.response.BookingResponse;
import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import com.doan1.booking.dto.response.ReviewEligibilityResponse;
import com.doan1.booking.entity.Booking;
import com.doan1.booking.enums.BookingReviewDecision;
import com.doan1.booking.enums.BookingStatus;
import com.doan1.booking.mapper.BookingMapper;
import com.doan1.booking.port.BookingCatalog;
import com.doan1.booking.port.ProviderDirectory;
import com.doan1.booking.repository.BookingRepository;
import com.doan1.security.Roles;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingServiceImpl implements BookingService {
  private final BookingRepository bookings;
  private final ProviderDirectory profiles;
  private final BookingCatalog catalog;
  private final BookingEventOutbox events;
  private final BookingCreationService creation;
  private final Clock clock;

  public BookingServiceImpl(
      BookingRepository bookings,
      ProviderDirectory profiles,
      BookingCatalog catalog,
      BookingEventOutbox events,
      BookingCreationService creation,
      Clock clock) {
    this.bookings = bookings;
    this.profiles = profiles;
    this.catalog = catalog;
    this.events = events;
    this.creation = creation;
    this.clock = clock;
  }

  @Override
  public BookingResponse create(
      UUID customerAccountId, String customerName, CreateBookingRequest input) {
    PackageDetailsResponse servicePackage = catalog.getApprovedPackage(input.packageId());
    ProviderDetailsResponse provider =
        profiles.getApprovedProvider(servicePackage.categoryId(), servicePackage.providerId());
    if (provider.categoryIds() == null
        || !provider.categoryIds().contains(servicePackage.categoryId())
        || !"APPROVED".equals(provider.status())) {
      throw new BusinessException(
          ErrorCode.VALIDATION_FAILED, "Nhà cung cấp không phục vụ danh mục của gói.");
    }

    String categoryName = catalog.getCategoryName(servicePackage.categoryId());
    return creation.reserve(
        customerAccountId, customerName, input, servicePackage, provider, categoryName);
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
    throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền xem lịch sử này.");
  }

  @Override
  @Transactional(readOnly = true)
  public long pendingAdminCount() {
    return bookings.countByStatus(BookingStatus.PENDING_ADMIN_REVIEW);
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
                    new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (booking.getStatus() != BookingStatus.PENDING_ADMIN_REVIEW) {
      throw new BusinessException(ErrorCode.INVALID_STATE, "Lịch hẹn này không chờ Admin duyệt.");
    }
    booking.setStatus(
        switch (decision) {
          case APPROVE -> BookingStatus.REQUESTED;
          case REJECT -> BookingStatus.REJECTED;
        });
    booking.markAdminReviewed(adminAccountId, clock.instant());
    events.writeAdminReviewEvent(booking);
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
                    new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (pendingBooking.getStatus() != BookingStatus.PENDING_ADMIN_REVIEW) {
      throw new BusinessException(ErrorCode.INVALID_STATE, "Lịch hẹn này không chờ Admin duyệt.");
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
                    new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy yêu cầu đặt lịch."));
    if (!booking.getProviderAccountId().equals(providerAccountId)) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không được cập nhật lịch hẹn này.");
    }
    if (!booking.getStatus().allowsProviderTransition(status)) {
      throw new BusinessException(ErrorCode.CONFLICT, "Không thể chuyển trạng thái lịch hẹn này.");
    }
    booking.setStatus(status);
    if (status == BookingStatus.COMPLETED) {
      events.writeCompletedEvent(booking);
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
                () -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lịch hẹn."));
    boolean isCustomer = booking.getCustomerAccountId().equals(callerAccountId);
    boolean isProvider = booking.getProviderAccountId().equals(callerAccountId);
    boolean isAdmin = Roles.ADMIN.equals(callerRole);
    if (!isCustomer && !isProvider && !isAdmin) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền hủy lịch hẹn này.");
    }
    if (!booking.getStatus().canCancel()) {
      throw new BusinessException(
          ErrorCode.CONFLICT,
          "Chỉ có thể hủy lịch hẹn đang ở trạng thái chờ duyệt hoặc đã xác nhận.");
    }
    boolean pendingReview = booking.getStatus() == BookingStatus.PENDING_ADMIN_REVIEW;
    booking.setStatus(BookingStatus.CANCELLED);
    if (pendingReview) events.writeAdminReviewEvent(booking);
    booking.setCancelReason(reason != null && !reason.isBlank() ? reason.trim() : null);

    String cancelledBy = isCustomer ? Roles.CUSTOMER : isProvider ? Roles.PROVIDER : Roles.ADMIN;
    events.writeCancelledEvent(booking, cancelledBy, booking.getCancelReason());
    return BookingMapper.toResponse(booking);
  }

  @Override
  @Transactional(readOnly = true)
  public ReviewEligibilityResponse reviewEligibility(
      UUID bookingId, UUID reviewerAccountId, String reviewerRole) {
    Booking booking =
        bookings
            .findById(bookingId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Booking not found."));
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
