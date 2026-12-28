package com.doan1.catalog.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.entity.ProviderSuspension;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.enums.PackageStatus;
import com.doan1.catalog.repository.ProviderSuspensionRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PackageQueryService {
  private final ServicePackageRepository packages;
  private final ProviderSuspensionRepository suspensions;

  public PackageQueryService(
      ServicePackageRepository packages, ProviderSuspensionRepository suspensions) {
    this.packages = packages;
    this.suspensions = suspensions;
  }

  @Transactional(readOnly = true)
  public PageResponse<PackageResponse> providerPackages(
      UUID accountId, int page, int size, String sort, String direction) {
    Specification<ServicePackage> specification =
        (root, query, builder) -> builder.equal(root.get("ownerAccountId"), accountId);
    return page(
        packages.findAll(specification, PageableFactory.create(page, size, sort, direction)));
  }

  @Transactional(readOnly = true)
  public PackageResponse providerPackage(UUID accountId, UUID packageId) {
    return packages
        .findByIdAndOwnerAccountId(packageId, accountId)
        .map(PackageMapper::response)
        .orElseThrow(this::notFound);
  }

  @Transactional(readOnly = true)
  public long pendingCount() {
    return packages.countByStatus(PackageStatus.PENDING_APPROVAL);
  }

  @Transactional(readOnly = true)
  public PageResponse<PackageResponse> pendingPackages(
      int page, int size, String sort, String direction) {
    return page(
        search(
            PackageStatus.PENDING_APPROVAL,
            null,
            null,
            null,
            null,
            null,
            false,
            false,
            PageableFactory.create(page, size, sort, direction)));
  }

  @Transactional(readOnly = true)
  public PageResponse<PackageResponse> adminPackages(
      PackageStatus status,
      String categoryId,
      UUID providerId,
      String query,
      int page,
      int size,
      String sort,
      String direction) {
    return page(
        search(
            status,
            categoryId,
            providerId,
            query,
            null,
            null,
            false,
            false,
            PageableFactory.create(page, size, sort, direction)));
  }

  @Transactional(readOnly = true)
  public PackageResponse adminPackage(UUID packageId) {
    return packages.findById(packageId).map(PackageMapper::response).orElseThrow(this::notFound);
  }

  @Transactional(readOnly = true)
  public PageResponse<PackageResponse> publicPackages(
      String categoryId,
      UUID providerId,
      String query,
      BigDecimal minPrice,
      BigDecimal maxPrice,
      int page,
      int size,
      String sort,
      String direction) {
    if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "minPrice cannot exceed maxPrice.");
    }
    Pageable pageable = PageableFactory.create(page, size, sort, direction);
    return page(
        search(
            PackageStatus.APPROVED,
            categoryId,
            providerId,
            query,
            minPrice,
            maxPrice,
            true,
            true,
            pageable));
  }

  @Transactional(readOnly = true)
  public PackageResponse publicPackage(UUID packageId) {
    return packages
        .findById(packageId)
        .filter(item -> item.getStatus() == PackageStatus.APPROVED)
        .filter(item -> item.getCategory().isActive())
        .filter(item -> !suspensions.existsByProviderIdAndSuspendedTrue(item.getProviderId()))
        .map(PackageMapper::response)
        .orElseThrow(this::notFound);
  }

  private Page<ServicePackage> search(
      PackageStatus status,
      String categoryId,
      UUID providerId,
      String query,
      BigDecimal minPrice,
      BigDecimal maxPrice,
      boolean activeCategoriesOnly,
      boolean publicOnly,
      Pageable pageable) {
    Specification<ServicePackage> specification =
        (root, criteriaQuery, builder) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (status != null) {
            predicates.add(builder.equal(root.get("status"), status));
          }
          if (categoryId != null) {
            predicates.add(builder.equal(root.get("category").get("id"), categoryId));
          }
          if (activeCategoriesOnly) {
            predicates.add(builder.isTrue(root.get("category").get("active")));
          }
          if (publicOnly) {
            // Packages of providers suspended by Admin are hidden from the public catalog.
            var suspendedProviders = criteriaQuery.subquery(UUID.class);
            var suspension = suspendedProviders.from(ProviderSuspension.class);
            suspendedProviders
                .select(suspension.get("providerId"))
                .where(builder.isTrue(suspension.get("suspended")));
            predicates.add(builder.not(root.get("providerId").in(suspendedProviders)));
          }
          if (providerId != null) {
            predicates.add(builder.equal(root.get("providerId"), providerId));
          }
          if (query != null && !query.isBlank()) {
            String pattern = "%" + query.trim().toLowerCase() + "%";
            predicates.add(
                builder.or(
                    builder.like(builder.lower(root.get("name")), pattern),
                    builder.like(builder.lower(root.get("description")), pattern)));
          }
          if (minPrice != null) {
            predicates.add(builder.greaterThanOrEqualTo(root.get("price"), minPrice));
          }
          if (maxPrice != null) {
            predicates.add(builder.lessThanOrEqualTo(root.get("price"), maxPrice));
          }
          return builder.and(predicates.toArray(Predicate[]::new));
        };
    return packages.findAll(specification, pageable);
  }

  private PageResponse<PackageResponse> page(Page<ServicePackage> page) {
    return new PageResponse<>(
        page.getContent().stream().map(PackageMapper::response).toList(),
        page.getTotalElements(),
        page.getTotalPages(),
        page.getSize(),
        page.getNumber());
  }

  private BusinessException notFound() {
    return new BusinessException(ErrorCode.NOT_FOUND, "Package not found.");
  }
}
