package com.doan1.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.doan1.api.BusinessException;
import com.doan1.review.client.BookingReviewEligibilityClient;
import com.doan1.review.dto.ReviewEligibility;
import com.doan1.review.entity.Review;
import com.doan1.review.entity.ReviewAdminAuditLog;
import com.doan1.review.entity.ReviewOutboxEvent;
import com.doan1.review.repository.ReviewAdminAuditLogRepository;
import com.doan1.review.repository.ReviewOutboxEventRepository;
import com.doan1.review.repository.ReviewRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReviewServiceTests {
  private ReviewRepository reviews;
  private ReviewOutboxEventRepository outbox;
  private BookingReviewEligibilityClient booking;
  private ReviewAdminAuditLogRepository auditLogs;
  private ReviewService service;

  @BeforeEach
  void setUp() {
    reviews = mock(ReviewRepository.class);
    outbox = mock(ReviewOutboxEventRepository.class);
    booking = mock(BookingReviewEligibilityClient.class);
    auditLogs = mock(ReviewAdminAuditLogRepository.class);
    when(auditLogs.save(any(ReviewAdminAuditLog.class))).thenAnswer(inv -> inv.getArgument(0));
    Clock clock = Clock.systemUTC();
    var events = new ReviewEventOutbox(outbox, new ObjectMapper().findAndRegisterModules(), clock);
    service =
        new ReviewService(
            reviews,
            new ReviewSubmissionWriter(reviews, events),
            booking,
            events,
            auditLogs,
            clock);
  }

  @Test
  void savesEligibleReviewAndTransactionalOutboxEvent() throws Exception {
    UUID reviewerId = UUID.randomUUID();
    UUID bookingId = UUID.randomUUID();
    UUID targetId = UUID.randomUUID();
    when(reviews.existsByBookingIdAndReviewerAccountId(bookingId, reviewerId)).thenReturn(false);
    when(booking.check(bookingId, reviewerId, "CUSTOMER"))
        .thenReturn(new ReviewEligibility(true, targetId, "PROVIDER"));
    when(reviews.save(any(Review.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(outbox.save(any(ReviewOutboxEvent.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var response = service.add(reviewerId, "CUSTOMER", bookingId, 5, "  Great work  ");

    assertEquals(bookingId, response.bookingId());
    assertEquals(targetId, response.targetId());
    assertEquals("Great work", response.comment());
    var savedEvent = forClass(ReviewOutboxEvent.class);
    verify(outbox).save(savedEvent.capture());
    var payload = new ObjectMapper().readTree(savedEvent.getValue().getPayload());
    assertEquals("ReviewSubmitted", payload.get("eventType").asText());
    assertEquals(response.id().toString(), payload.get("reviewId").asText());
  }

  @Test
  void rejectsDuplicateReviewBeforeCheckingBooking() {
    UUID reviewerId = UUID.randomUUID();
    UUID bookingId = UUID.randomUUID();
    when(reviews.existsByBookingIdAndReviewerAccountId(bookingId, reviewerId)).thenReturn(true);

    assertThrows(
        BusinessException.class,
        () -> service.add(reviewerId, "CUSTOMER", bookingId, 4, "Already reviewed"));

    verify(booking, never()).check(bookingId, reviewerId, "CUSTOMER");
    verify(reviews, never()).save(any(Review.class));
    verify(outbox, never()).save(any(ReviewOutboxEvent.class));
  }

  @Test
  void userCanUpdateOwnReviewAndPublishesReviewSubmittedEvent() throws Exception {
    UUID reviewerId = UUID.randomUUID();
    UUID reviewId = UUID.randomUUID();
    UUID targetId = UUID.randomUUID();
    Review existing =
        new Review(
            reviewId,
            UUID.randomUUID(),
            reviewerId,
            "CUSTOMER",
            targetId,
            "PROVIDER",
            3,
            "Bình thường",
            java.time.Instant.now());

    when(reviews.findById(reviewId)).thenReturn(java.util.Optional.of(existing));
    when(outbox.save(any(ReviewOutboxEvent.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    var updated = service.update(reviewerId, reviewId, 5, "Rất hài lòng sau khi hỗ trợ");

    assertEquals(5, updated.rating());
    assertEquals("Rất hài lòng sau khi hỗ trợ", updated.comment());
    var event = forClass(ReviewOutboxEvent.class);
    verify(outbox).save(event.capture());
    var submitted =
        new ObjectMapper()
            .findAndRegisterModules()
            .readValue(event.getValue().getPayload(), com.doan1.events.ReviewSubmittedEvent.class);
    assertEquals(existing.getUpdatedAt(), submitted.occurredAt());
  }

  @Test
  void rejectsUpdatingAnotherReviewersReview() {
    UUID reviewerId = UUID.randomUUID();
    UUID ownerId = UUID.randomUUID();
    UUID reviewId = UUID.randomUUID();
    Review existing =
        new Review(
            reviewId,
            UUID.randomUUID(),
            ownerId,
            "CUSTOMER",
            UUID.randomUUID(),
            "PROVIDER",
            3,
            "Bình thường",
            java.time.Instant.now());
    when(reviews.findById(reviewId)).thenReturn(java.util.Optional.of(existing));

    BusinessException exception =
        assertThrows(
            BusinessException.class,
            () -> service.update(reviewerId, reviewId, 5, "Không phải chủ sở hữu"));

    assertEquals(com.doan1.api.ErrorCode.FORBIDDEN, exception.code());
    verify(outbox, never()).save(any(ReviewOutboxEvent.class));
  }

  @Test
  void adminCanModerateReview() {
    UUID adminId = UUID.randomUUID();
    UUID reviewId = UUID.randomUUID();
    Review existing =
        new Review(
            reviewId,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "CUSTOMER",
            UUID.randomUUID(),
            "PROVIDER",
            1,
            "Spam thô tục",
            java.time.Instant.now());

    when(reviews.findById(reviewId)).thenReturn(java.util.Optional.of(existing));

    var moderated = service.moderate(adminId, reviewId, true, "Vi phạm tiêu chuẩn cộng đồng");

    org.junit.jupiter.api.Assertions.assertTrue(moderated.hidden());
    assertEquals("Vi phạm tiêu chuẩn cộng đồng", moderated.hiddenReason());
    verify(auditLogs).save(any(ReviewAdminAuditLog.class));
  }
}
