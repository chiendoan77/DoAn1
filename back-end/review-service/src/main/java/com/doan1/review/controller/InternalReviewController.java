package com.doan1.review.controller;

import com.doan1.api.PageResponse;
import com.doan1.review.dto.ReviewVisibilityItemResponse;
import com.doan1.review.service.ReviewVisibilityQuery;
import com.doan1.security.ServiceApiKeyValidator;
import org.springframework.beans.factory.annotation.Value;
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

  private final ReviewVisibilityQuery reviews;
  private final String serviceApiKey;

  public InternalReviewController(
      ReviewVisibilityQuery reviews, @Value("${service.api-keys.profile:}") String serviceApiKey) {
    this.reviews = reviews;
    this.serviceApiKey = serviceApiKey;
  }

  @GetMapping("/provider-visibility")
  public PageResponse<ReviewVisibilityItemResponse> providerVisibility(
      @RequestHeader(name = "X-Service-Api-Key", required = false) String suppliedKey,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "200") int size) {
    requireServiceKey(suppliedKey);
    return reviews.providerVisibility(page, size);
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
