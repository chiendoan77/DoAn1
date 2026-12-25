package com.doan1.profile.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.profile.client.CatalogCategoryClient;
import com.doan1.profile.client.IdentityAccountClient;
import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.InternalProviderResponse;
import com.doan1.profile.dto.response.ProviderEligibilityResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.entity.AdminAuditLog;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.entity.ProviderRatingReview;
import com.doan1.profile.enums.ProviderCategoryStatus;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.repository.AdminAuditLogRepository;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.profile.repository.ProviderRatingReviewRepository;
import com.doan1.security.Roles;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProviderProfileService {
  private static final int MAX_PROVIDER_PAGE_SIZE = 12;

  private final ProviderProfileRepository providers;
  private final IdentityAccountClient identity;
  private final CatalogCategoryClient catalogCategories;
  private final ProviderRatingReviewRepository ratingReviews;
  private final AdminAuditLogRepository auditLogs;
  private final ProviderDecisionEventOutbox decisionEvents;
  private final ProviderCategoryService providerCategories;
  private final Clock clock;

  public ProviderProfileService(
      ProviderProfileRepository providers,
      IdentityAccountClient identity,
      CatalogCategoryClient catalogCategories,
      ProviderRatingReviewRepository ratingReviews,
      AdminAuditLogRepository auditLogs,
      ProviderDecisionEventOutbox decisionEvents,
      ProviderCategoryService providerCategories,
      Clock clock) {
    this.providers = providers;
    this.identity = identity;
    this.catalogCategories = catalogCategories;
    this.ratingReviews = ratingReviews;
    this.auditLogs = auditLogs;
    this.decisionEvents = decisionEvents;
    this.providerCategories = providerCategories;
    this.clock = clock;
  }

  public List<ProviderResponse> providers(String categoryId, int limit) {
    return providerPage(categoryId, 0, limit).content();
  }

  public PageResponse<ProviderResponse> providerPage(String categoryId, int page, int limit) {
    catalogCategories.requireActiveCategory(providerCategories.normalizeCategory(categoryId));
    Page<ProviderProfile> result =
        providers.findPublicByCategory(
            providerCategories.normalizeCategory(categoryId),
            ProviderCategoryStatus.APPROVED,
            ProviderStatus.APPROVED,
            PageRequest.of(
                PaginationUtils.safePage(page),
                Math.min(PaginationUtils.safeSize(limit), MAX_PROVIDER_PAGE_SIZE)));
    return new PageResponse<>(
        result.getContent().stream().map(ProfileMapper::toResponse).toList(),
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }

  public PageResponse<ProviderResponse> searchProviders(
      String categoryId, String q, Double minRating, String sort, int page, int limit) {
    String normalizedCategory =
        categoryId != null && !categoryId.isBlank()
            ? providerCategories.normalizeCategory(categoryId)
            : null;
    if (normalizedCategory != null) {
      catalogCategories.requireActiveCategory(normalizedCategory);
    }
    String query = q != null && !q.isBlank() ? q.trim() : null;
    Sort providerSort =
        switch (sort == null ? "rating" : sort) {
          case "reviews" ->
              Sort.by(Sort.Direction.DESC, "reviewCount")
                  .and(Sort.by(Sort.Direction.DESC, "rating"))
                  .and(Sort.by(Sort.Direction.ASC, "fullName"));
          case "name" -> Sort.by(Sort.Direction.ASC, "fullName");
          default ->
              Sort.by(Sort.Direction.DESC, "rating")
                  .and(Sort.by(Sort.Direction.DESC, "reviewCount"))
                  .and(Sort.by(Sort.Direction.ASC, "fullName"));
        };
    Page<ProviderProfile> result =
        providers.searchPublicProviders(
            normalizedCategory,
            ProviderCategoryStatus.APPROVED,
            query,
            minRating,
            ProviderStatus.APPROVED,
            PageRequest.of(
                PaginationUtils.safePage(page),
                Math.min(PaginationUtils.safeSize(limit), MAX_PROVIDER_PAGE_SIZE),
                providerSort));
    return new PageResponse<>(
        result.getContent().stream().map(ProfileMapper::toResponse).toList(),
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }

  public ProviderResponse provider(UUID providerId) {
    ProviderProfile profile =
        providers
            .findById(providerId)
            .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
    return ProfileMapper.toResponse(profile);
  }

  public ProviderResponse providerForCategory(String categoryId, UUID providerId) {
    catalogCategories.requireActiveCategory(providerCategories.normalizeCategory(categoryId));
    String normalizedCategoryId = providerCategories.normalizeCategory(categoryId);
    ProviderProfile profile =
        providers
            .findById(providerId)
            .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
            .filter(p -> p.getApprovedCategoryIds().contains(normalizedCategoryId))
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
    return ProfileMapper.toResponse(profile);
  }

  public InternalProviderResponse internalProvider(UUID providerId, String categoryId) {
    catalogCategories.requireActiveCategory(providerCategories.normalizeCategory(categoryId));
    String normalizedCategoryId = providerCategories.normalizeCategory(categoryId);
    ProviderProfile profile =
        providers
            .findById(providerId)
            .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
            .filter(p -> p.getApprovedCategoryIds().contains(normalizedCategoryId))
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Provider is not approved for this category."));
    if (!identity.isActive(profile.getIdentityAccountId())) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider is not available.");
    }
    return ProfileMapper.toInternalResponse(profile);
  }

  @Transactional
  public com.doan1.profile.dto.response.OwnProviderProfileResponse apply(
      UUID accountId, ProviderApplicationRequest input) {
    requireActiveAccount(accountId);
    Set<String> normalizedCategoryIds = providerCategories.normalizeCategories(input.categoryIds());
    ProviderProfile profile = providers.findByIdentityAccountId(accountId).orElse(null);
    if (profile == null) {
      profile =
          providers.save(
              new ProviderProfile(
                  accountId,
                  input.fullName().trim(),
                  input.phoneNumber().trim(),
                  normalizedCategoryIds,
                  input.address().trim(),
                  input.imageUrl().trim(),
                  input.description().trim(),
                  ProviderStatus.PENDING,
                  clock.instant()));
    } else if (profile.getStatus() != ProviderStatus.PENDING) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Hồ sơ đã được gửi hoặc đã có kết quả duyệt.");
    }
    return ProfileMapper.toOwnResponse(profile);
  }

  public com.doan1.profile.dto.response.OwnProviderProfileResponse ownProfile(UUID accountId) {
    requireActiveAccount(accountId);
    return providers
        .findByIdentityAccountId(accountId)
        .map(ProfileMapper::toOwnResponse)
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
  }

  @Transactional
  public com.doan1.profile.dto.response.OwnProviderProfileResponse updateOwnProfile(
      UUID accountId, ProviderApplicationRequest input) {
    requireActiveAccount(accountId);
    Set<String> normalizedCategoryIds = providerCategories.normalizeCategories(input.categoryIds());
    ProviderProfile profile =
        providers
            .findByIdentityAccountId(accountId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
    profile.updateProfile(
        input.fullName().trim(),
        input.phoneNumber().trim(),
        normalizedCategoryIds,
        input.address().trim(),
        input.imageUrl().trim(),
        input.description().trim(),
        clock.instant());
    return ProfileMapper.toOwnResponse(profile);
  }

  public List<ProviderResponse> pendingProviders() {
    return providers.findByStatusOrderByCreatedAtAsc(ProviderStatus.PENDING).stream()
        .map(ProfileMapper::toResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public PageResponse<AdminProviderResponse> adminProviders(int page, int size) {
    Page<ProviderProfile> result =
        providers.findAll(
            PageRequest.of(
                PaginationUtils.safePage(page),
                PaginationUtils.safeSize(size),
                Sort.by("fullName").ascending()));
    List<AdminProviderResponse> content =
        result.getContent().stream()
            .map(
                profile -> {
                  ProviderResponse provider = ProfileMapper.toResponse(profile);
                  return new AdminProviderResponse(
                      provider.id(),
                      provider.fullName(),
                      provider.categoryIds(),
                      provider.categories(),
                      provider.address(),
                      provider.imageUrl(),
                      provider.description(),
                      provider.status(),
                      profile.isSuspended(),
                      provider.rating(),
                      provider.reviewCount(),
                      provider.rejectionReason());
                })
            .toList();
    return new PageResponse<>(
        content,
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }

  @Transactional
  public ProviderResponse decideProvider(UUID adminId, UUID id, ProviderDecisionRequest decision) {
    ProviderProfile profile =
        providers
            .findById(id)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ."));
    if (profile.getStatus() != ProviderStatus.PENDING) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Hồ sơ này đã được xử lý.", ErrorCode.INVALID_STATE);
    }
    Instant now = clock.instant();
    profile.setStatus(decision.approved() ? ProviderStatus.APPROVED : ProviderStatus.REJECTED);
    profile.setRejectionReason(decision.reason());
    if (decision.approved()) {
      profile.approvePendingCategories(adminId, now);
    }

    String action = decision.approved() ? "PROVIDER_APPROVED" : "PROVIDER_REJECTED";
    String detail =
        decision.reason() != null && !decision.reason().isBlank() ? decision.reason() : null;
    auditLogs.save(
        new AdminAuditLog(adminId, action, "PROVIDER_PROFILE", id.toString(), detail, now));

    String eventType = decision.approved() ? "ProviderApproved" : "ProviderRejected";
    decisionEvents.enqueueProviderDecision(
        eventType, profile.getId(), profile.getIdentityAccountId(), decision.reason());
    return ProfileMapper.toResponse(profile);
  }

  @Transactional
  public ProviderResponse adminCreateProvider(
      UUID adminId, com.doan1.profile.dto.request.AdminCreateProviderRequest input) {
    requireNewAdminProviderImageTarget(input.identityAccountId());
    Set<String> normalizedCategoryIds =
        providerCategories.normalizeCategories(List.copyOf(input.categoryIds()));
    Instant now = clock.instant();
    ProviderProfile profile =
        new ProviderProfile(
            input.identityAccountId(),
            input.fullName().trim(),
            normalizedCategoryIds,
            input.address().trim(),
            input.imageUrl().trim(),
            input.description().trim(),
            ProviderStatus.APPROVED,
            now);
    ProviderProfile saved = providers.save(profile);
    auditLogs.save(
        new AdminAuditLog(
            adminId,
            "ADMIN_CREATE_PROVIDER",
            "PROVIDER_PROFILE",
            saved.getId().toString(),
            "fullName=" + input.fullName().trim(),
            now));
    return ProfileMapper.toResponse(saved);
  }

  public void requireNewAdminProviderImageTarget(UUID identityAccountId) {
    if (!identity.isActive(identityAccountId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hoạt động.");
    }
    if (!identity.hasRole(identityAccountId, Roles.PROVIDER)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Tài khoản này không phải tài khoản nhà cung cấp.");
    }
    if (providers.findByIdentityAccountId(identityAccountId).isPresent()) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Tài khoản này đã có hồ sơ nhà cung cấp.");
    }
  }

  public void requireActiveProviderAccount(UUID accountId) {
    requireActiveAccount(accountId);
  }

  public void requireNotSuspendedProvider(UUID accountId) {
    providers
        .findByIdentityAccountId(accountId)
        .ifPresent(
            profile -> {
              if (profile.isSuspended()) {
                throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Hồ sơ nhà cung cấp đang bị tạm khóa.");
              }
            });
  }

  public ProviderEligibilityResponse eligibility(UUID accountId, String categoryId) {
    boolean active = identity.isActive(accountId);
    String normalizedCategoryId = providerCategories.normalizeCategory(categoryId);
    return providers
        .findByIdentityAccountId(accountId)
        .map(
            p ->
                new ProviderEligibilityResponse(
                    active
                        && p.getStatus() == ProviderStatus.APPROVED
                        && !p.isSuspended()
                        && p.getApprovedCategoryIds().contains(normalizedCategoryId),
                    p.getId()))
        .orElse(new ProviderEligibilityResponse(false, null));
  }

  // A hidden review stops counting; unhiding puts it back. Presence of the stored row is the
  // counted state.
  @Transactional
  public void setRatingReviewVisibility(
      UUID reviewId, UUID providerId, int rating, boolean hidden) {
    if (hidden) {
      removeRatingReview(reviewId, providerId);
    } else {
      addRatingReview(reviewId, providerId, rating);
    }
  }

  private void removeRatingReview(UUID reviewId, UUID providerId) {
    ProviderProfile profile =
        providers
            .findByIdForUpdate(providerId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ nhà cung cấp."));
    java.util.Optional<ProviderRatingReview> counted = ratingReviews.findById(reviewId);
    if (counted.isEmpty()) return;
    int count = profile.getReviewCount();
    ratingReviews.delete(counted.get());
    if (count <= 1) {
      profile.setRatingAndReviewCount(0.0, 0);
      return;
    }
    double average = ((profile.getRating() * count) - counted.get().getRating()) / (count - 1);
    profile.setRatingAndReviewCount(average, count - 1);
  }

  @Transactional
  public void addRatingReview(UUID reviewId, UUID providerId, int rating) {
    ProviderProfile profile =
        providers
            .findByIdForUpdate(providerId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ nhà cung cấp."));
    java.util.Optional<ProviderRatingReview> existing = ratingReviews.findById(reviewId);
    if (existing.isPresent()) {
      // Review edited after submission: replace its contribution in the running average.
      ProviderRatingReview previous = existing.get();
      int count = profile.getReviewCount();
      if (previous.getRating() == rating || count <= 0) return;
      double average = ((profile.getRating() * count) - previous.getRating() + rating) / count;
      previous.setRating(rating);
      ratingReviews.save(previous);
      profile.setRatingAndReviewCount(average, count);
      return;
    }
    ratingReviews.save(new ProviderRatingReview(reviewId, providerId, rating, clock.instant()));
    int previousCount = profile.getReviewCount();
    double average = ((profile.getRating() * previousCount) + rating) / (previousCount + 1);
    profile.setRatingAndReviewCount(average, previousCount + 1);
  }

  @Transactional
  public void setSuspended(UUID adminId, UUID id, boolean suspended) {
    ProviderProfile profile =
        providers
            .findById(id)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ."));
    profile.setSuspended(suspended);
    auditLogs.save(
        new AdminAuditLog(
            adminId,
            suspended ? "PROVIDER_SUSPENDED" : "PROVIDER_UNSUSPENDED",
            "PROVIDER_PROFILE",
            id.toString(),
            null,
            clock.instant()));
    // Catalog keeps its own copy of this flag so public package listings can hide the provider's
    // packages.
    decisionEvents.enqueueSuspensionChanged(id, suspended);
  }

  /** Re-emits the suspension state of every currently suspended provider, for catalog backfill. */
  @Transactional
  public int republishSuspensionState() {
    List<ProviderProfile> suspended =
        providers.findAll().stream().filter(ProviderProfile::isSuspended).toList();
    suspended.forEach(profile -> decisionEvents.enqueueSuspensionChanged(profile.getId(), true));
    return suspended.size();
  }

  private void requireActiveAccount(UUID accountId) {
    if (!identity.isActive(accountId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hoạt động.");
    }
  }
}
