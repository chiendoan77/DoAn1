package com.doan1.profile.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.response.InternalProviderResponse;
import com.doan1.profile.dto.response.ProviderEligibilityResponse;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.port.AccountDirectory;
import com.doan1.profile.port.CategoryDirectory;
import com.doan1.profile.repository.ProviderProfileRepository;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderProfileService {

  private final ProviderProfileRepository providers;
  private final AccountDirectory identity;
  private final CategoryDirectory catalogCategories;
  private final ProviderCategoryService providerCategories;
  private final ProviderDecisionEventOutbox events;
  private final Clock clock;

  public ProviderProfileService(
      ProviderProfileRepository providers,
      AccountDirectory identity,
      CategoryDirectory catalogCategories,
      ProviderCategoryService providerCategories,
      ProviderDecisionEventOutbox events,
      Clock clock) {
    this.providers = providers;
    this.identity = identity;
    this.catalogCategories = catalogCategories;
    this.providerCategories = providerCategories;
    this.events = events;
    this.clock = clock;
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
                    new BusinessException(
                        ErrorCode.NOT_FOUND, "Provider is not approved for this category."));
    if (!identity.isActive(profile.getIdentityAccountId())) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "Provider is not available.");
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
      events.enqueueProviderDecision("ProviderSubmitted", profile.getId(), accountId, null);
    } else if (profile.getStatus() != ProviderStatus.PENDING) {
      throw new BusinessException(
          ErrorCode.CONFLICT, "Hồ sơ đã được gửi hoặc đã có kết quả duyệt.");
    }
    return ProfileMapper.toOwnResponse(profile);
  }

  public com.doan1.profile.dto.response.OwnProviderProfileResponse ownProfile(UUID accountId) {
    requireActiveAccount(accountId);
    return providers
        .findByIdentityAccountId(accountId)
        .map(ProfileMapper::toOwnResponse)
        .orElseThrow(
            () -> new BusinessException(ErrorCode.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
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
                    new BusinessException(ErrorCode.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
    boolean alreadyPending = profile.getStatus() == ProviderStatus.PENDING;
    profile.updateProfile(
        input.fullName().trim(),
        input.phoneNumber().trim(),
        normalizedCategoryIds,
        input.address().trim(),
        input.imageUrl().trim(),
        input.description().trim(),
        clock.instant());
    if (!alreadyPending) {
      events.enqueueProviderDecision("ProviderSubmitted", profile.getId(), accountId, null);
    }
    return ProfileMapper.toOwnResponse(profile);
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
                throw new BusinessException(
                    ErrorCode.FORBIDDEN, "Hồ sơ nhà cung cấp đang bị tạm khóa.");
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

  private void requireActiveAccount(UUID accountId) {
    if (!identity.isActive(accountId)) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản không hoạt động.");
    }
  }
}
