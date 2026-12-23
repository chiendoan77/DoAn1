package com.doan1.review.service;

import com.doan1.api.PaginationUtils;
import com.doan1.events.ReviewSubmittedEvent;
import com.doan1.events.ReviewVisibilityChangedEvent;
import com.doan1.review.client.BookingReviewEligibilityClient;
import com.doan1.review.dto.PublicReviewResponse;
import com.doan1.review.dto.ReviewEligibility;
import com.doan1.review.dto.ReviewResponse;
import com.doan1.review.entity.Review;
import com.doan1.review.entity.ReviewAdminAuditLog;
import com.doan1.review.entity.ReviewOutboxEvent;
import com.doan1.review.repository.ReviewAdminAuditLogRepository;
import com.doan1.review.repository.ReviewOutboxEventRepository;
import com.doan1.review.repository.ReviewRepository;
import com.doan1.security.Roles;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReviewService {
  private final ReviewRepository reviews;
  private final ReviewOutboxEventRepository outbox;
  private final BookingReviewEligibilityClient booking;
  private final ObjectMapper objectMapper;
  private final ReviewAdminAuditLogRepository auditLogs;
  private final Clock clock;

  public ReviewService(
      ReviewRepository reviews,
      ReviewOutboxEventRepository outbox,
      BookingReviewEligibilityClient booking,
      ObjectMapper objectMapper,
      ReviewAdminAuditLogRepository auditLogs,
      Clock clock) {
    this.reviews = reviews;
    this.outbox = outbox;
    this.booking = booking;
    this.objectMapper = objectMapper;
    this.auditLogs = auditLogs;
    this.clock = clock;
  }

  @Transactional
  public ReviewResponse add(
      UUID reviewerId, String reviewerRole, UUID bookingId, int rating, String comment) {
    if (!Roles.CUSTOMER.equals(reviewerRole) && !Roles.PROVIDER.equals(reviewerRole)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Vai trò này không thể gửi đánh giá.");
    }
    if (reviews.existsByBookingIdAndReviewerAccountId(bookingId, reviewerId)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Bạn đã gửi đánh giá cho booking này.");
    }
    ReviewEligibility eligibility = booking.check(bookingId, reviewerId, reviewerRole);
    Review review =
        reviews.save(
            new Review(
                null,
                bookingId,
                reviewerId,
                reviewerRole,
                eligibility.targetId(),
                eligibility.targetRole(),
                rating,
                comment == null ? "" : comment.trim(),
                clock.instant()));
    try {
      UUID eventId = UUID.randomUUID();
      outbox.save(
          new ReviewOutboxEvent(
              eventId,
              review.getId(),
              "ReviewSubmitted",
              objectMapper.writeValueAsString(
                  new ReviewSubmittedEvent(
                      eventId,
                      "ReviewSubmitted",
                      review.getId(),
                      review.getTargetId(),
                      review.getTargetRole(),
                      review.getRating(),
                      review.getCreatedAt())),
              clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize ReviewSubmitted event.", exception);
    }
    return response(review);
  }

  @Transactional
  public ReviewResponse update(UUID reviewerId, UUID reviewId, int rating, String comment) {
    Review review =
        reviews
            .findById(reviewId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đánh giá."));
    if (!review.getReviewerAccountId().equals(reviewerId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Bạn không thể sửa đánh giá của người khác.");
    }
    if (review.isHidden()) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Đánh giá này đã bị ẩn bởi quản trị viên.");
    }
    Instant now = clock.instant();
    review.update(rating, comment == null ? "" : comment.trim(), now);
    try {
      UUID eventId = UUID.randomUUID();
      outbox.save(
          new ReviewOutboxEvent(
              eventId,
              review.getId(),
              "ReviewSubmitted",
              objectMapper.writeValueAsString(
                  new ReviewSubmittedEvent(
                      eventId,
                      "ReviewSubmitted",
                      review.getId(),
                      review.getTargetId(),
                      review.getTargetRole(),
                      review.getRating(),
                      review.getCreatedAt())),
              clock.instant()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize ReviewSubmitted event.", exception);
    }
    return response(review);
  }

  @Transactional
  public ReviewResponse moderate(UUID adminId, UUID reviewId, boolean hidden, String reason) {
    Review review =
        reviews
            .findById(reviewId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đánh giá."));
    boolean wasHidden = review.isHidden();
    review.setHidden(hidden, reason != null ? reason.trim() : null, clock.instant());
    if (wasHidden != hidden) {
      publishVisibilityChange(review);
    }
    auditLogs.save(
        new ReviewAdminAuditLog(
            adminId,
            hidden ? "REVIEW_HIDDEN" : "REVIEW_UNHIDDEN",
            "REVIEW",
            reviewId.toString(),
            reason != null ? reason.trim() : null,
            clock.instant()));
    return response(review);
  }

  @Transactional(readOnly = true)
  public List<PublicReviewResponse> targetReviews(UUID targetId, int page, int size) {
    return reviews
        .findByTargetIdAndHiddenFalseOrderByCreatedAtDesc(
            targetId,
            PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)))
        .getContent()
        .stream()
        .map(ReviewService::publicResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<ReviewResponse> adminReviews(int page, int size) {
    return reviews
        .findAllByOrderByCreatedAtDesc(
            PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)))
        .getContent()
        .stream()
        .map(ReviewService::response)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<ReviewResponse> mine(UUID accountId) {
    return mine(accountId, 0, 20);
  }

  @Transactional(readOnly = true)
  public List<ReviewResponse> mine(UUID accountId, int page, int size) {
    return reviews
        .findByReviewerAccountIdOrderByCreatedAtDesc(
            accountId,
            PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)))
        .getContent()
        .stream()
        .map(ReviewService::response)
        .toList();
  }

  private static PublicReviewResponse publicResponse(Review review) {
    return new PublicReviewResponse(
        review.getId(),
        review.getReviewerRole(),
        review.getTargetRole(),
        review.getRating(),
        review.getComment(),
        review.getUpdatedAt(),
        review.getCreatedAt());
  }

  private void publishVisibilityChange(Review review) {
    Instant now = clock.instant();
    try {
      UUID eventId = UUID.randomUUID();
      outbox.save(
          new ReviewOutboxEvent(
              eventId,
              review.getId(),
              "ReviewVisibilityChanged",
              objectMapper.writeValueAsString(
                  new ReviewVisibilityChangedEvent(
                      eventId,
                      "ReviewVisibilityChanged",
                      review.getId(),
                      review.getTargetId(),
                      review.getTargetRole(),
                      review.getRating(),
                      review.isHidden(),
                      now)),
              now));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(
          "Could not serialize ReviewVisibilityChanged event.", exception);
    }
  }

  private static ReviewResponse response(Review review) {
    return new ReviewResponse(
        review.getId(),
        review.getBookingId(),
        review.getReviewerAccountId(),
        review.getReviewerRole(),
        review.getTargetId(),
        review.getTargetRole(),
        review.getRating(),
        review.getComment(),
        review.isHidden(),
        review.getHiddenReason(),
        review.getUpdatedAt(),
        review.getCreatedAt());
  }
}
