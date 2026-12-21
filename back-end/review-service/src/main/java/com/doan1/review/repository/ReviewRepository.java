package com.doan1.review.repository;

import com.doan1.review.entity.Review;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
  boolean existsByBookingIdAndReviewerAccountId(UUID bookingId, UUID reviewerAccountId);

  List<Review> findByReviewerAccountIdOrderByCreatedAtDesc(UUID reviewerAccountId);

  Page<Review> findByReviewerAccountIdOrderByCreatedAtDesc(
      UUID reviewerAccountId, Pageable pageable);

  Page<Review> findByTargetIdAndHiddenFalseOrderByCreatedAtDesc(UUID targetId, Pageable pageable);

  Page<Review> findAllByOrderByCreatedAtDesc(Pageable pageable);

  Page<Review> findByTargetRoleOrderByIdAsc(String targetRole, Pageable pageable);
}
