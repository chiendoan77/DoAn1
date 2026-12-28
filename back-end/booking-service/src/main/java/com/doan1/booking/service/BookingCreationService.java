package com.doan1.booking.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.booking.dto.request.CreateBookingRequest;
import com.doan1.booking.dto.response.BookingResponse;
import com.doan1.booking.dto.response.PackageDetailsResponse;
import com.doan1.booking.dto.response.ProviderDetailsResponse;
import com.doan1.booking.entity.Booking;
import com.doan1.booking.enums.BookingStatus;
import com.doan1.booking.mapper.BookingMapper;
import com.doan1.booking.repository.BookingRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingCreationService {
  private final BookingRepository bookings;
  private final BookingCreationLockManager creationLocks;
  private final BookingEventOutbox events;
  private final Clock clock;

  public BookingCreationService(
      BookingRepository bookings,
      BookingCreationLockManager creationLocks,
      BookingEventOutbox events,
      Clock clock) {
    this.bookings = bookings;
    this.events = events;
    this.creationLocks = creationLocks;
    this.clock = clock;
  }

  @Transactional
  public BookingResponse reserve(
      UUID customerAccountId,
      String customerName,
      CreateBookingRequest input,
      PackageDetailsResponse servicePackage,
      ProviderDetailsResponse provider,
      String categoryName) {
    // The second open booking is held for Admin review; a third is rejected.
    creationLocks.lockCustomerCategory(customerAccountId, servicePackage.categoryId());
    if (bookings.existsByCustomerAccountIdAndPackageIdAndScheduledAtAndStatusIn(
        customerAccountId,
        input.packageId(),
        input.scheduledAt(),
        List.of(
            BookingStatus.REQUESTED, BookingStatus.PENDING_ADMIN_REVIEW, BookingStatus.ACCEPTED))) {
      throw new BusinessException(
          ErrorCode.CONFLICT, "Bạn đã có yêu cầu đặt lịch trùng gói và thời gian.");
    }
    long openBookingCount =
        bookings.countOpenBookingsByCategory(customerAccountId, servicePackage.categoryId());
    if (openBookingCount >= 2) {
      throw new BusinessException(
          ErrorCode.BOOKING_QUOTA_EXCEEDED,
          "Bạn đã có 2 lịch hẹn đang mở trong danh mục này. Vui lòng hoàn thành hoặc hủy bớt trước khi đặt lịch mới.");
    }

    // FR-BK-04: Check slot overlap for provider [scheduledAt, endAt)
    OffsetDateTime newEnd = Booking.endTime(input.scheduledAt(), servicePackage.durationMinutes());
    creationLocks.lockProviderSchedule(provider.identityAccountId());
    if (bookings.countOverlappingBookings(provider.identityAccountId(), input.scheduledAt(), newEnd)
        > 0) {
      throw new BusinessException(
          ErrorCode.CONFLICT, "Nhà cung cấp đã có lịch hẹn khác trong khung giờ này.");
    }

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
    if (booking.getStatus() == BookingStatus.PENDING_ADMIN_REVIEW) {
      events.writeAdminReviewEvent(booking);
    }
    return BookingMapper.toResponse(booking);
  }
}
