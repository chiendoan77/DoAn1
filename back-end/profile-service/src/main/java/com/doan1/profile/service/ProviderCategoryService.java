package com.doan1.profile.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.profile.client.CatalogCategoryClient;
import com.doan1.profile.client.IdentityAccountClient;
import com.doan1.profile.dto.request.ProviderCategoryDecisionRequest;
import com.doan1.profile.dto.request.ProviderCategoryRegistrationRequest;
import com.doan1.profile.dto.response.CategoryRequestResponse;
import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.OwnProviderProfileResponse;
import com.doan1.profile.entity.AdminAuditLog;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderCategoryStatus;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.repository.AdminAuditLogRepository;
import com.doan1.profile.repository.ProviderProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProviderCategoryService {
  private final ProviderProfileRepository providers;
  private final IdentityAccountClient identity;
  private final CatalogCategoryClient catalogCategories;
  private final AdminAuditLogRepository auditLogs;
  private final ProviderDecisionEventOutbox decisionEvents;
  private final Clock clock;

  public ProviderCategoryService(
      ProviderProfileRepository providers,
      IdentityAccountClient identity,
      CatalogCategoryClient catalogCategories,
      AdminAuditLogRepository auditLogs,
      ProviderDecisionEventOutbox decisionEvents,
      Clock clock) {
    this.providers = providers;
    this.identity = identity;
    this.catalogCategories = catalogCategories;
    this.auditLogs = auditLogs;
    this.decisionEvents = decisionEvents;
    this.clock = clock;
  }

  @Transactional
  public OwnProviderProfileResponse registerCategories(
      UUID accountId, ProviderCategoryRegistrationRequest input) {
    requireActiveAccount(accountId);
    ProviderProfile profile =
        providers
            .findByIdentityAccountId(accountId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
    if (profile.getStatus() != ProviderStatus.APPROVED || profile.isSuspended()) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Hồ sơ phải được duyệt và không bị tạm khóa.");
    }
    Set<String> normalizedCategoryIds = normalizeCategories(input.categoryIds());
    Instant now = clock.instant();
    for (String categoryId : normalizedCategoryIds) {
      if (!profile.requestCategory(categoryId, now)) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT, "Danh mục đã được đăng ký hoặc đang chờ duyệt.");
      }
    }
    return ProfileMapper.toOwnResponse(profile);
  }

  @Transactional
  public void withdrawCategory(UUID accountId, String categoryId) {
    requireActiveAccount(accountId);
    ProviderProfile profile =
        providers
            .findByIdentityAccountId(accountId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
    String normalizedCategoryId = normalizeCategory(categoryId);
    ProviderCategoryStatus status = profile.categoryStatus(normalizedCategoryId);
    if (status == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục chưa được đăng ký.");
    }
    if (status != ProviderCategoryStatus.PENDING
        || !profile.withdrawCategory(normalizedCategoryId)) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Chỉ có thể rút yêu cầu đang chờ duyệt.", ErrorCode.INVALID_STATE);
    }
  }

  @Transactional(readOnly = true)
  public PageResponse<CategoryRequestResponse> categoryRequests(
      ProviderCategoryStatus status, int page, int size) {
    Page<CategoryRequestResponse> result =
        providers.findCategoryRequests(
            status, PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)));
    return new PageResponse<>(
        result.getContent(),
        result.getTotalElements(),
        result.getTotalPages(),
        result.getSize(),
        result.getNumber());
  }

  @Transactional
  public CategoryResponse decideCategory(
      UUID adminId, UUID providerId, String categoryId, ProviderCategoryDecisionRequest decision) {
    String normalizedCategoryId = normalizeCategory(categoryId);
    boolean approved = decision.decision() == ProviderCategoryDecisionRequest.Decision.APPROVE;
    String reason = decision.reason() == null ? null : decision.reason().trim();
    if (!approved && (reason == null || reason.isBlank())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Cần nhập lý do khi từ chối danh mục.");
    }
    ProviderProfile profile =
        providers
            .findById(providerId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ."));
    if (profile.categoryStatus(normalizedCategoryId) == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục chưa được đăng ký.");
    }
    Instant now = clock.instant();
    if (!profile.reviewCategory(normalizedCategoryId, adminId, approved, reason, now)) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT, "Yêu cầu danh mục đã được xử lý.", ErrorCode.INVALID_STATE);
    }

    String eventType = approved ? "ProviderCategoryApproved" : "ProviderCategoryRejected";
    String action = approved ? "PROVIDER_CATEGORY_APPROVED" : "PROVIDER_CATEGORY_REJECTED";
    auditLogs.save(
        new AdminAuditLog(
            adminId,
            action,
            "PROVIDER_CATEGORY",
            providerId.toString(),
            "categoryId=" + normalizedCategoryId + (reason == null ? "" : "; reason=" + reason),
            now));
    decisionEvents.enqueueCategoryDecision(
        eventType, providerId, profile.getIdentityAccountId(), normalizedCategoryId, reason);
    return new CategoryResponse(
        normalizedCategoryId,
        profile.categoryStatus(normalizedCategoryId),
        profile.getCategories().stream()
            .filter(category -> category.getCategoryId().equals(normalizedCategoryId))
            .findFirst()
            .orElseThrow()
            .getRejectionReason());
  }

  Set<String> normalizeCategories(List<String> categoryIds) {
    Set<String> normalized = new LinkedHashSet<>();
    for (String categoryId : categoryIds) {
      String id = normalizeCategory(categoryId);
      if (!normalized.add(id)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh mục không được lặp lại.");
      }
      catalogCategories.requireActiveCategory(id);
    }
    return Set.copyOf(normalized);
  }

  String normalizeCategory(String categoryId) {
    return categoryId.toLowerCase(Locale.ROOT);
  }

  private void requireActiveAccount(UUID accountId) {
    if (!identity.isActive(accountId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hoạt động.");
    }
  }
}
