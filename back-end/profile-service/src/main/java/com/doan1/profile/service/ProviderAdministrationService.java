package com.doan1.profile.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.entity.AdminAuditLog;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.port.AccountDirectory;
import com.doan1.profile.repository.AdminAuditLogRepository;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.security.Roles;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderAdministrationService {
  private final ProviderProfileRepository providers;
  private final AccountDirectory identity;
  private final AdminAuditLogRepository auditLogs;
  private final ProviderDecisionEventOutbox decisionEvents;
  private final ProviderCategoryService providerCategories;
  private final Clock clock;

  public ProviderAdministrationService(
      ProviderProfileRepository providers,
      AccountDirectory identity,
      AdminAuditLogRepository auditLogs,
      ProviderDecisionEventOutbox decisionEvents,
      ProviderCategoryService providerCategories,
      Clock clock) {
    this.providers = providers;
    this.identity = identity;
    this.auditLogs = auditLogs;
    this.decisionEvents = decisionEvents;
    this.providerCategories = providerCategories;
    this.clock = clock;
  }

  public record PendingCounts(long providers, long categories) {}

  @Transactional(readOnly = true)
  public PendingCounts pendingCounts() {
    return new PendingCounts(
        providers.countByStatus(ProviderStatus.PENDING),
        providers.countAdditionalCategoryRequests());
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
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ."));
    if (profile.getStatus() != ProviderStatus.PENDING) {
      throw new BusinessException(ErrorCode.INVALID_STATE, "Hồ sơ này đã được xử lý.");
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
    var account = identity.fetchStatus(identityAccountId);
    if (!"ACTIVE".equals(account.status())) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản không hoạt động.");
    }
    if (!Roles.PROVIDER.equals(account.role())) {
      throw new BusinessException(
          ErrorCode.CONFLICT, "Tài khoản này không phải tài khoản nhà cung cấp.");
    }
    if (providers.findByIdentityAccountId(identityAccountId).isPresent()) {
      throw new BusinessException(ErrorCode.CONFLICT, "Tài khoản này đã có hồ sơ nhà cung cấp.");
    }
  }

  @Transactional
  public void setSuspended(UUID adminId, UUID id, boolean suspended) {
    ProviderProfile profile =
        providers
            .findById(id)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ."));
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
}
