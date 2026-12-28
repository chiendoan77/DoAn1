package com.doan1.profile.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.api.PaginationUtils;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderCategoryStatus;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.mapper.ProfileMapper;
import com.doan1.profile.port.CategoryDirectory;
import com.doan1.profile.repository.ProviderProfileRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class ProviderDiscoveryService {
  private static final int MAX_PROVIDER_PAGE_SIZE = 12;
  private final ProviderProfileRepository providers;
  private final CategoryDirectory catalogCategories;
  private final ProviderCategoryService providerCategories;

  public ProviderDiscoveryService(
      ProviderProfileRepository providers,
      CategoryDirectory catalogCategories,
      ProviderCategoryService providerCategories) {
    this.providers = providers;
    this.catalogCategories = catalogCategories;
    this.providerCategories = providerCategories;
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
                () -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
    return ProfileMapper.toResponse(profile);
  }

  public ProviderResponse providerForCategory(String categoryId, UUID providerId) {
    String normalizedCategoryId = providerCategories.normalizeCategory(categoryId);
    catalogCategories.requireActiveCategory(normalizedCategoryId);
    ProviderProfile profile =
        providers
            .findById(providerId)
            .filter(p -> p.getStatus() == ProviderStatus.APPROVED && !p.isSuspended())
            .filter(p -> p.getApprovedCategoryIds().contains(normalizedCategoryId))
            .orElseThrow(
                () -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy nhà cung cấp."));
    return ProfileMapper.toResponse(profile);
  }
}
