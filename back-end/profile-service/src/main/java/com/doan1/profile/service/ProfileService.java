package com.doan1.profile.service;

import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.request.CustomerProfileRequest;
import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.AdminProviderPageResponse;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.InternalProviderResponse;
import com.doan1.profile.dto.response.ProviderEligibilityResponse;
import com.doan1.profile.dto.response.ProviderPageResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.client.IdentityAccountClient;
import com.doan1.profile.entity.AdminAuditLog;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.repository.AdminAuditLogRepository;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.profile.repository.CustomerProfileRepository;
import com.doan1.profile.entity.CustomerProfile;
import com.doan1.profile.repository.ProviderRatingReviewRepository;
import com.doan1.profile.entity.ProviderRatingReview;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ProfileService {
    private static final int MAX_PROVIDER_PAGE_SIZE = 12;

    private final ProviderProfileRepository providers;
    private final IdentityAccountClient identity;
    private final ProviderRatingReviewRepository ratingReviews;
    private final CustomerProfileRepository customerProfiles;
    private final RabbitTemplate rabbitTemplate;
    private final AdminAuditLogRepository auditLogs;

    public ProfileService(ProviderProfileRepository providers, IdentityAccountClient identity,
            ProviderRatingReviewRepository ratingReviews, CustomerProfileRepository customerProfiles,
            @Autowired(required = false) RabbitTemplate rabbitTemplate,
            AdminAuditLogRepository auditLogs) {
        this.providers = providers;
        this.identity = identity;
        this.ratingReviews = ratingReviews;
        this.customerProfiles = customerProfiles;
        this.rabbitTemplate = rabbitTemplate;
        this.auditLogs = auditLogs;
    }

    @Transactional(readOnly = true)
    public com.doan1.profile.dto.response.CustomerProfileResponse customerProfile(UUID accountId) {
        return customerProfiles.findById(accountId).map(ProfileService::customerResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hồ sơ khách hàng chưa được tạo."));
    }

    @Transactional
    public com.doan1.profile.dto.response.CustomerProfileResponse updateCustomerProfile(
            UUID accountId, CustomerProfileRequest input) {
        CustomerProfile profile = customerProfiles.findById(accountId)
                .orElseGet(() -> new CustomerProfile(accountId, input.displayName().trim(),
                        input.phoneNumber().trim(), input.defaultAddress().trim()));
        profile.update(input.displayName().trim(), input.phoneNumber().trim(), input.defaultAddress().trim(),
                input.avatarUrl() == null || input.avatarUrl().isBlank() ? null : input.avatarUrl().trim());
        return customerResponse(customerProfiles.save(profile));
    }

    private static com.doan1.profile.dto.response.CustomerProfileResponse customerResponse(CustomerProfile profile) {
        return new com.doan1.profile.dto.response.CustomerProfileResponse(
                profile.getDisplayName(), profile.getPhoneNumber(), profile.getDefaultAddress(), profile.getUpdatedAt(),
                profile.getAvatarUrl());
    }

    public List<CategoryResponse> categories() { return CategoryResponse.all(); }

    public List<ProviderResponse> providers(String categoryId, int limit) {
        return providerPage(categoryId, 0, limit).content();
    }

    public ProviderPageResponse providerPage(String categoryId, int page, int limit) {
        requireCategory(categoryId);
        Page<ProviderProfile> result = providers.findPublicByCategory(
                normalizeCategory(categoryId), ProviderStatus.APPROVED,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(limit, MAX_PROVIDER_PAGE_SIZE))));
        return new ProviderPageResponse(
                result.getContent().stream().map(ProfileMapper::toResponse).toList(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getSize(),
                result.getNumber());
    }

    public ProviderPageResponse searchProviders(String categoryId, String q, Double minRating, String sort, int page, int limit) {
        String normalizedCategory = categoryId != null && !categoryId.isBlank() ? normalizeCategory(categoryId) : null;
        String query = q != null && !q.isBlank() ? q.trim() : null;
        Sort providerSort = switch (sort == null ? "rating" : sort) {
            case "reviews" -> Sort.by(Sort.Direction.DESC, "reviewCount")
                    .and(Sort.by(Sort.Direction.DESC, "rating"))
                    .and(Sort.by(Sort.Direction.ASC, "fullName"));
            case "name" -> Sort.by(Sort.Direction.ASC, "fullName");
            default -> Sort.by(Sort.Direction.DESC, "rating")
                    .and(Sort.by(Sort.Direction.DESC, "reviewCount"))
                    .and(Sort.by(Sort.Direction.ASC, "fullName"));
        };
        Page<ProviderProfile> result = providers.searchPublicProviders(
                normalizedCategory, query, minRating, ProviderStatus.APPROVED,
                  PageRequest.of(Math.max(0, page), Math.max(1, Math.min(limit, MAX_PROVIDER_PAGE_SIZE)), providerSort));
        return new ProviderPageResponse(
                result.getContent().stream().map(ProfileMapper::toResponse).toList(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.getSize(),
                result.getNumber());
    }

    public ProviderResponse provider(UUID providerId) {
        ProviderProfile profile = providers.findById(providerId)
                .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
        return ProfileMapper.toResponse(profile);
    }

    public ProviderResponse providerForCategory(String categoryId, UUID providerId) {
        requireCategory(categoryId);
        String normalizedCategoryId = normalizeCategory(categoryId);
        ProviderProfile profile = providers.findById(providerId)
                .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
                .filter(p -> p.getCategoryIds().contains(normalizedCategoryId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
        return ProfileMapper.toResponse(profile);
    }

    public InternalProviderResponse internalProvider(UUID providerId, String categoryId) {
        requireCategory(categoryId);
        String normalizedCategoryId = normalizeCategory(categoryId);
        ProviderProfile profile = providers.findById(providerId)
                .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
                .filter(p -> p.getCategoryIds().contains(normalizedCategoryId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider is not approved for this category."));
        if (!identity.isActive(profile.getIdentityAccountId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Provider is not available.");
        }
        return ProfileMapper.toInternalResponse(profile);
    }

    @Transactional
    public com.doan1.profile.dto.response.OwnProviderProfileResponse apply(
            UUID accountId, ProviderApplicationRequest input) {
        requireActiveAccount(accountId);
        Set<String> normalizedCategoryIds = normalizeCategories(input.categoryIds());
        ProviderProfile profile = providers.findByIdentityAccountId(accountId).orElse(null);
        if (profile == null) {
            profile = providers.save(new ProviderProfile(accountId, input.fullName().trim(),
                    input.phoneNumber().trim(), normalizedCategoryIds,
                    input.address().trim(), input.imageUrl().trim(), input.description().trim(), ProviderStatus.PENDING));
        } else if (profile.getStatus() != ProviderStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hồ sơ đã được gửi hoặc đã có kết quả duyệt.");
        }
        return ProfileMapper.toOwnResponse(profile);
    }

    public com.doan1.profile.dto.response.OwnProviderProfileResponse ownProfile(UUID accountId) {
        requireActiveAccount(accountId);
        return providers.findByIdentityAccountId(accountId).map(ProfileMapper::toOwnResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
    }

    @Transactional
    public com.doan1.profile.dto.response.OwnProviderProfileResponse updateOwnProfile(
            UUID accountId, ProviderApplicationRequest input) {
        requireActiveAccount(accountId);
        Set<String> normalizedCategoryIds = normalizeCategories(input.categoryIds());
        ProviderProfile profile = providers.findByIdentityAccountId(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bạn chưa gửi hồ sơ nhà cung cấp."));
        profile.updateProfile(input.fullName().trim(), input.phoneNumber().trim(), normalizedCategoryIds,
                input.address().trim(),
                input.imageUrl().trim(), input.description().trim());
        return ProfileMapper.toOwnResponse(profile);
    }

    public List<ProviderResponse> pendingProviders() {
        return providers.findByStatusOrderByCreatedAtAsc(ProviderStatus.PENDING)
                .stream().map(ProfileMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AdminProviderPageResponse adminProviders(int page, int size) {
        Page<ProviderProfile> result = providers.findAll(PageRequest.of(
                Math.max(0, page), Math.max(1, Math.min(size, 100)), Sort.by("fullName").ascending()));
        List<AdminProviderResponse> content = result.getContent().stream().map(profile -> {
            ProviderResponse provider = ProfileMapper.toResponse(profile);
            return new AdminProviderResponse(provider.id(), provider.fullName(), provider.categoryIds(),
                    provider.categories(), provider.address(), provider.imageUrl(), provider.description(),
                    provider.status(), profile.isSuspended(), provider.rating(), provider.reviewCount(),
                    provider.rejectionReason());
        }).toList();
        return new AdminProviderPageResponse(content, result.getTotalElements(), result.getTotalPages(),
                result.getSize(), result.getNumber());
    }

    @Transactional
    public ProviderResponse decideProvider(UUID adminId, UUID id, ProviderDecisionRequest decision) {
        ProviderProfile profile = providers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ."));
        if (profile.getStatus() != ProviderStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hồ sơ này đã được xử lý.");
        }
        profile.setStatus(decision.approved() ? ProviderStatus.APPROVED : ProviderStatus.REJECTED);
        profile.setRejectionReason(decision.reason());

        // Ghi audit log
        String action = decision.approved() ? "PROVIDER_APPROVED" : "PROVIDER_REJECTED";
        String detail = decision.reason() != null && !decision.reason().isBlank() ? decision.reason() : null;
        auditLogs.save(new AdminAuditLog(adminId, action, "PROVIDER_PROFILE", id.toString(), detail));

        if (rabbitTemplate != null) {
            try {
                com.doan1.profile.event.ProviderDecisionEvent event = new com.doan1.profile.event.ProviderDecisionEvent(
                        UUID.randomUUID(),
                        decision.approved() ? "ProviderApproved" : "ProviderRejected",
                        profile.getId(),
                        profile.getIdentityAccountId(),
                        decision.reason()
                );
                rabbitTemplate.convertAndSend("doan1.events",
                        "profile.provider." + (decision.approved() ? "approved" : "rejected"), event);
            } catch (Exception ignored) {
            }
        }
        return ProfileMapper.toResponse(profile);
    }

    @Transactional
    public ProviderResponse adminCreateProvider(UUID adminId, com.doan1.profile.dto.request.AdminCreateProviderRequest input) {
        if (!identity.isActive(input.identityAccountId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hoạt động.");
        }
        if (providers.findByIdentityAccountId(input.identityAccountId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tài khoản này đã có hồ sơ nhà cung cấp.");
        }
        Set<String> normalizedCategoryIds = input.categoryIds().stream()
                .map(ProfileService::normalizeCategory)
                .collect(java.util.stream.Collectors.toSet());
        ProviderProfile profile = new ProviderProfile(
                input.identityAccountId(),
                input.fullName().trim(),
                normalizedCategoryIds,
                input.address().trim(),
                input.imageUrl().trim(),
                input.description().trim(),
                ProviderStatus.APPROVED
        );
        ProviderProfile saved = providers.save(profile);
        auditLogs.save(new AdminAuditLog(adminId, "ADMIN_CREATE_PROVIDER", "PROVIDER_PROFILE",
                saved.getId().toString(), "fullName=" + input.fullName().trim()));
        return ProfileMapper.toResponse(saved);
    }

    public ProviderEligibilityResponse eligibility(UUID accountId) {
        boolean active = identity.isActive(accountId);
        return providers.findByIdentityAccountId(accountId)
                .map(p -> new ProviderEligibilityResponse(
                        active && p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended(), p.getId()))
                .orElse(new ProviderEligibilityResponse(false, null));
    }

    @Transactional
    public void addRatingReview(UUID reviewId, UUID providerId, int rating) {
        if (ratingReviews.existsById(reviewId)) return;
        ProviderProfile profile = providers.findByIdForUpdate(providerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ nhà cung cấp."));
        if (ratingReviews.existsById(reviewId)) return;
        ratingReviews.save(new ProviderRatingReview(reviewId, providerId, rating));
        int previousCount = profile.getReviewCount();
        double average = ((profile.getRating() * previousCount) + rating) / (previousCount + 1);
        profile.setRatingAndReviewCount(average, previousCount + 1);
    }

    private void requireActiveAccount(UUID accountId) {
        if (!identity.isActive(accountId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản không hoạt động.");
        }
    }

    @Transactional
    public void setSuspended(UUID adminId, UUID id, boolean suspended) {
        ProviderProfile profile = providers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ."));
        profile.setSuspended(suspended);
        auditLogs.save(new AdminAuditLog(adminId,
                suspended ? "PROVIDER_SUSPENDED" : "PROVIDER_UNSUSPENDED",
                "PROVIDER_PROFILE", id.toString(), null));
    }

    private static void requireCategory(String categoryId) {
        if (categoryId == null || CategoryResponse.all().stream().noneMatch(c -> c.id().equals(normalizeCategory(categoryId)))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Danh mục dịch vụ không tồn tại.");
        }
    }

    private static String normalizeCategory(String categoryId) {
        return categoryId.toLowerCase(Locale.ROOT);
    }

    private static Set<String> normalizeCategories(List<String> categoryIds) {
        categoryIds.forEach(ProfileService::requireCategory);
        return categoryIds.stream().map(ProfileService::normalizeCategory).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
}
