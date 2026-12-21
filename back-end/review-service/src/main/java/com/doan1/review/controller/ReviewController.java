package com.doan1.review.controller;

import com.doan1.api.PaginationUtils;
import com.doan1.review.dto.PublicReviewResponse;
import com.doan1.review.dto.ReviewRequest;
import com.doan1.review.dto.ReviewResponse;
import com.doan1.review.service.ReviewService;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReviewController {
  private final ReviewService reviews;
  private final JwtPrincipalService principals;

  public ReviewController(ReviewService reviews, JwtPrincipalService principals) {
    this.reviews = reviews;
    this.principals = principals;
  }

  @PostMapping("/api/reviews")
  public ReviewResponse add(HttpServletRequest request, @Valid @RequestBody ReviewRequest input) {
    JwtPrincipalService.Principal reviewer = principals.authenticate(request);
    return reviews.add(
        reviewer.accountId(), reviewer.role(), input.bookingId(), input.rating(), input.comment());
  }

  @PutMapping("/api/reviews/{reviewId}")
  public ReviewResponse update(
      HttpServletRequest request,
      @PathVariable java.util.UUID reviewId,
      @Valid @RequestBody com.doan1.review.dto.UpdateReviewRequest input) {
    JwtPrincipalService.Principal reviewer = principals.authenticate(request);
    return reviews.update(reviewer.accountId(), reviewId, input.rating(), input.comment());
  }

  @PatchMapping("/api/admin/reviews/{reviewId}/moderation")
  @RequiresRole(Roles.ADMIN)
  public ReviewResponse moderate(
      HttpServletRequest request,
      @PathVariable java.util.UUID reviewId,
      @Valid @RequestBody com.doan1.review.dto.ModerateReviewRequest input) {
    var admin = principals.current(request);
    return reviews.moderate(admin.accountId(), reviewId, input.hidden(), input.reason());
  }

  @GetMapping("/api/reviews/target/{targetId}")
  public List<PublicReviewResponse> targetReviews(
      @PathVariable java.util.UUID targetId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    int safeSize = PaginationUtils.safeSize(size);
    int safePage = PaginationUtils.safePage(page);
    return reviews.targetReviews(targetId, safePage, safeSize);
  }

  @GetMapping("/api/admin/reviews")
  @RequiresRole(Roles.ADMIN)
  public List<ReviewResponse> adminReviews(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    int safeSize = PaginationUtils.safeSize(size);
    int safePage = PaginationUtils.safePage(page);
    return reviews.adminReviews(safePage, safeSize);
  }

  @GetMapping("/api/reviews/mine")
  public List<ReviewResponse> mine(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    int safeSize = PaginationUtils.safeSize(size);
    int safePage = PaginationUtils.safePage(page);
    return reviews.mine(principals.authenticate(request).accountId(), safePage, safeSize);
  }
}
