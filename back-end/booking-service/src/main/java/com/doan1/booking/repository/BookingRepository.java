package com.doan1.booking.repository;

import com.doan1.booking.entity.Booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;
import java.util.Collection;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    List<Booking> findByCustomerAccountIdOrderByCreatedAtDesc(UUID customerAccountId);

    List<Booking> findByProviderAccountIdOrderByCreatedAtDesc(UUID providerAccountId);

    Page<Booking> findByCustomerAccountIdOrderByCreatedAtDesc(UUID customerAccountId, Pageable pageable);
    Page<Booking> findByProviderAccountIdOrderByCreatedAtDesc(UUID providerAccountId, Pageable pageable);
    Page<Booking> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<Booking> findByStatusOrderByCreatedAtDesc(com.doan1.booking.enums.BookingStatus status, Pageable pageable);

    Optional<Booking> findFirstByCustomerAccountIdAndCategoryIdAndIdNotAndStatusInOrderByCreatedAtDesc(
            UUID customerAccountId, String categoryId, UUID bookingId,
            Collection<com.doan1.booking.enums.BookingStatus> statuses);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(b) FROM Booking b WHERE b.providerAccountId = :providerAccountId " +
            "AND b.status IN (com.doan1.booking.enums.BookingStatus.REQUESTED, com.doan1.booking.enums.BookingStatus.PENDING_ADMIN_REVIEW, com.doan1.booking.enums.BookingStatus.ACCEPTED) " +
            "AND b.scheduledAt < :newEnd AND b.endAt > :newStart")
    long countOverlappingBookings(
            @org.springframework.data.repository.query.Param("providerAccountId") UUID providerAccountId,
            @org.springframework.data.repository.query.Param("newStart") java.time.OffsetDateTime newStart,
            @org.springframework.data.repository.query.Param("newEnd") java.time.OffsetDateTime newEnd);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(b) FROM Booking b WHERE b.customerAccountId = :customerAccountId " +
            "AND b.categoryId = :categoryId " +
            "AND b.status IN (com.doan1.booking.enums.BookingStatus.REQUESTED, com.doan1.booking.enums.BookingStatus.PENDING_ADMIN_REVIEW, com.doan1.booking.enums.BookingStatus.ACCEPTED)")
    long countOpenBookingsByCategory(
            @org.springframework.data.repository.query.Param("customerAccountId") UUID customerAccountId,
            @org.springframework.data.repository.query.Param("categoryId") String categoryId);

    boolean existsByCustomerAccountIdAndPackageIdAndScheduledAtAndStatusIn(
            UUID customerAccountId, UUID packageId, java.time.OffsetDateTime scheduledAt,
            Collection<com.doan1.booking.enums.BookingStatus> statuses);
}
