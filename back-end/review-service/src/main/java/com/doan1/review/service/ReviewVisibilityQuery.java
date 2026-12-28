package com.doan1.review.service;

import com.doan1.api.PageResponse;
import com.doan1.review.dto.ReviewVisibilityItemResponse;
import com.doan1.review.entity.Review;
import com.doan1.review.repository.ReviewRepository;
import com.doan1.security.Roles;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class ReviewVisibilityQuery {
  private static final int MAX_PAGE_SIZE = 500;
  private final ReviewRepository reviews;

  public ReviewVisibilityQuery(ReviewRepository reviews) {
    this.reviews = reviews;
  }

  public PageResponse<ReviewVisibilityItemResponse> providerVisibility(int page, int size) {
    int safePage = Math.max(page, 0);
    int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    Page<Review> result =
        reviews.findByTargetRoleOrderByIdAsc(Roles.PROVIDER, PageRequest.of(safePage, safeSize));
    return new PageResponse<>(
        result.getContent().stream()
            .map(
                review ->
                    new ReviewVisibilityItemResponse(
                        review.getId(),
                        review.getTargetId(),
                        review.getRating(),
                        review.isHidden()))
            .toList(),
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }
}
