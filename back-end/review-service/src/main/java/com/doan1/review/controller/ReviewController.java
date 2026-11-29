package com.doan1.review.controller;

import com.doan1.review.dto.ReviewRequest;
import com.doan1.review.dto.ReviewResponse;
import com.doan1.security.JwtPrincipalService;
import com.doan1.review.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
public class ReviewController {
    private final ReviewService reviews;
    private final JwtPrincipalService principals;
    private final byte[] migrationKey;

    public ReviewController(ReviewService reviews, JwtPrincipalService principals,
            @Value("${service.api-keys.migration:}") String migrationKey) {
        this.reviews = reviews;
        this.principals = principals;
        this.migrationKey = migrationKey.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/api/reviews")
    public ReviewResponse add(HttpServletRequest request, @Valid @RequestBody ReviewRequest input) {
        JwtPrincipalService.Principal reviewer = principals.authenticate(request);
        return reviews.add(reviewer.accountId(), reviewer.role(), input.bookingId(), input.rating(), input.comment());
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
    public ReviewResponse moderate(
            HttpServletRequest request,
            @PathVariable java.util.UUID reviewId,
            @Valid @RequestBody com.doan1.review.dto.ModerateReviewRequest input) {
        var admin = principals.requireRole(request, "ADMIN");
        return reviews.moderate(admin.accountId(), reviewId, input.hidden(), input.reason());
    }

    @GetMapping("/api/reviews/target/{targetId}")
    public List<ReviewResponse> targetReviews(
            @PathVariable java.util.UUID targetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        return reviews.targetReviews(targetId, safePage, safeSize);
    }

    @GetMapping("/api/admin/reviews")
    public List<ReviewResponse> adminReviews(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        principals.requireRole(request, "ADMIN");
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        return reviews.adminReviews(safePage, safeSize);
    }

    @GetMapping("/api/reviews/mine")
    public List<ReviewResponse> mine(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        return reviews.mine(principals.authenticate(request).accountId(), safePage, safeSize);
    }

    @PostMapping("/internal/migration/reviews/import")
    public int importLegacy(@RequestHeader(name = "X-Service-Api-Key", required = false) String suppliedKey,
            @RequestBody List<ReviewResponse> legacyReviews) {
        if (migrationKey.length < 32) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Review migration key is not configured.");
        }
        if (suppliedKey == null || !MessageDigest.isEqual(
                migrationKey, suppliedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid migration API key is required.");
        }
        return reviews.importLegacy(legacyReviews);
    }
}
