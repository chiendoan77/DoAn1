package com.doan1.review.controller;

import com.doan1.api.PageResponse;
import com.doan1.review.dto.ReviewVisibilityItemResponse;
import com.doan1.review.entity.Review;
import com.doan1.review.repository.ReviewRepository;
import com.doan1.security.Roles;
import com.doan1.security.ServiceApiKeyValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/reviews")
public class InternalReviewController {
  private static final int MIN_KEY_LENGTH = 32;
  private static final int MAX_PAGE_SIZE = 500;

  private final ReviewRepository reviews;
  private final String serviceApiKey;

  public InternalReviewController(
      ReviewRepository reviews, @Value("${service.api-keys.profile:}") String serviceApiKey) {
    this.reviews = reviews;
    this.serviceApiKey = serviceApiKey;
  }

  @GetMapping("/provider-visibility")
  public PageResponse<ReviewVisibilityItemResponse> providerVisibility(
      @RequestHeader(name = "X-Service-Api-Key", required = false) String suppliedKey,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "200") int size) {
    requireServiceKey(suppliedKey);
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

  private void requireServiceKey(String suppliedKey) {
    if (!ServiceApiKeyValidator.isConfigured(serviceApiKey, MIN_KEY_LENGTH)) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Internal API key is not configured.");
    }
    if (!ServiceApiKeyValidator.matches(serviceApiKey, suppliedKey)) {
      throw new ResponseStatusException(
          HttpStatus.UNAUTHORIZED, "A valid service API key is required.");
    }
  }
}
