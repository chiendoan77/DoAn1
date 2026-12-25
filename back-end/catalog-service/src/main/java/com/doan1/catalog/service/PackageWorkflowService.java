package com.doan1.catalog.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.api.PageResponse;
import com.doan1.catalog.dto.request.CreatePackageRequest;
import com.doan1.catalog.dto.request.UpdatePackageRequest;
import com.doan1.catalog.dto.response.HistoryResponse;
import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.entity.Category;
import com.doan1.catalog.entity.ProviderSuspension;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.enums.HistoryAction;
import com.doan1.catalog.enums.PackageStatus;
import com.doan1.catalog.repository.CategoryRepository;
import com.doan1.catalog.repository.ProviderSuspensionRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PackageWorkflowService {
  private final ServicePackageRepository packages;
  private final CategoryRepository categories;
  private final PackageHistoryService packageHistory;
  private final PackageEventOutboxService packageEvents;
  private final ProviderSuspensionRepository suspensions;
  private final Clock clock;

  public PackageWorkflowService(
      ServicePackageRepository packages,
      CategoryRepository categories,
      PackageHistoryService packageHistory,
      PackageEventOutboxService packageEvents,
      ProviderSuspensionRepository suspensions,
      Clock clock) {
    this.packages = packages;
    this.categories = categories;
    this.packageHistory = packageHistory;
    this.packageEvents = packageEvents;
    this.suspensions = suspensions;
    this.clock = clock;
  }

  @Transactional
  public PackageResponse create(UUID accountId, UUID providerId, CreatePackageRequest request) {
    Category category = activeCategory(request.categoryId());
    ServicePackage servicePackage =
        new ServicePackage(
            accountId,
            providerId,
            category,
            request.name().trim(),
            request.description().trim(),
            request.price(),
            request.durationMinutes(),
            request.providerPhone(),
            clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, accountId, HistoryAction.CREATED, null);
    return response(servicePackage);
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
        .map(this::response)
        .orElseThrow(this::notFound);
  }

  @Transactional
  public PackageResponse update(
      UUID accountId, UUID currentProviderId, UUID packageId, UpdatePackageRequest request) {
    ServicePackage servicePackage = ownedPackage(packageId, accountId);
    if (currentProviderId != null) {
      requireSameProvider(servicePackage, currentProviderId);
    }
    requireVersion(servicePackage, request.expectedVersion());
    if (servicePackage.getStatus() == PackageStatus.PENDING_APPROVAL) {
      throw conflict("Packages awaiting approval cannot be edited.");
    }
    PackageStatus previousStatus = servicePackage.getStatus();
    Category category = activeCategory(request.categoryId());
    servicePackage.updateContent(
        category,
        request.name().trim(),
        request.description().trim(),
        request.price(),
        request.durationMinutes(),
        request.providerPhone(),
        clock.instant());
    packages.saveAndFlush(servicePackage);
    HistoryAction action =
        switch (previousStatus) {
          case REJECTED -> HistoryAction.EDITED_AFTER_REJECTION;
          case INACTIVE -> HistoryAction.EDITED_AFTER_INACTIVATION;
          case APPROVED -> HistoryAction.RESUBMITTED;
          default -> HistoryAction.UPDATED;
        };
    packageHistory.record(servicePackage, accountId, action, null);
    if (previousStatus == PackageStatus.APPROVED) {
      packageEvents.enqueue("PackageResubmitted", servicePackage, null, null);
    }
    return response(servicePackage);
  }

  @Transactional
  public void delete(UUID accountId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = ownedPackage(packageId, accountId);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.DRAFT
        && servicePackage.getStatus() != PackageStatus.REJECTED) {
      throw conflict("Only draft or rejected packages can be deleted.");
    }
    packageHistory.record(servicePackage, accountId, HistoryAction.DELETED, null);
    packages.delete(servicePackage);
    packages.flush();
  }

  @Transactional
  public PackageResponse submit(
      UUID accountId, UUID currentProviderId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = ownedPackage(packageId, accountId);
    requireSameProvider(servicePackage, currentProviderId);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.DRAFT) {
      throw conflict("Only draft packages can be submitted.");
    }
    activeCategory(servicePackage.getCategory().getId());
    boolean resubmission = servicePackage.hasBeenSubmitted();
    servicePackage.submit(clock.instant());
    packages.saveAndFlush(servicePackage);
    HistoryAction action = resubmission ? HistoryAction.RESUBMITTED : HistoryAction.SUBMITTED;
    packageHistory.record(servicePackage, accountId, action, null);
    packageEvents.enqueue(
        resubmission ? "PackageResubmitted" : "PackageSubmitted", servicePackage, null, null);
    return response(servicePackage);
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
    return packages.findById(packageId).map(this::response).orElseThrow(this::notFound);
  }

  @Transactional
  public PackageResponse approve(UUID adminId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = pendingPackage(packageId, expectedVersion);
    servicePackage.approve(clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, adminId, HistoryAction.APPROVED, null);
    packageEvents.enqueue("PackageApproved", servicePackage, adminId, null);
    return response(servicePackage);
  }

  @Transactional
  public PackageResponse reject(UUID adminId, UUID packageId, String reason, long expectedVersion) {
    ServicePackage servicePackage = pendingPackage(packageId, expectedVersion);
    reason = reason.trim();
    servicePackage.reject(reason, clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, adminId, HistoryAction.REJECTED, reason);
    packageEvents.enqueue("PackageRejected", servicePackage, adminId, reason);
    return response(servicePackage);
  }

  @Transactional(readOnly = true)
  public List<HistoryResponse> history(UUID packageId) {
    return packageHistory.history(packageId);
  }

  @Transactional
  public PackageResponse deactivate(UUID adminId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = packages.findById(packageId).orElseThrow(this::notFound);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.APPROVED) {
      throw conflict("Only approved packages can be deactivated.");
    }
    servicePackage.deactivate(clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, adminId, HistoryAction.DEACTIVATED, null);
    packageEvents.enqueue("PackageDeactivated", servicePackage, adminId, null);
    return response(servicePackage);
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
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minPrice cannot exceed maxPrice.");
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
        .map(this::response)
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
        page.getContent().stream().map(this::response).toList(),
        page.getTotalElements(),
        page.getTotalPages(),
        page.getSize(),
        page.getNumber());
  }

  private PackageResponse response(ServicePackage servicePackage) {
    Category category = servicePackage.getCategory();
    return new PackageResponse(
        servicePackage.getId(),
        servicePackage.getProviderId(),
        category.getId(),
        servicePackage.getName(),
        servicePackage.getDescription(),
        servicePackage.getPrice(),
        servicePackage.getDurationMinutes(),
        servicePackage.getProviderPhone(),
        servicePackage.getStatus(),
        servicePackage.getRejectionReason(),
        servicePackage.getVersion(),
        servicePackage.getCreatedAt(),
        servicePackage.getUpdatedAt());
  }

  private Category activeCategory(String categoryId) {
    return categories
        .findById(categoryId)
        .filter(Category::isActive)
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category is unavailable."));
  }

  private ServicePackage ownedPackage(UUID packageId, UUID accountId) {
    return packages.findByIdAndOwnerAccountId(packageId, accountId).orElseThrow(this::notFound);
  }

  private ServicePackage pendingPackage(UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = packages.findById(packageId).orElseThrow(this::notFound);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.PENDING_APPROVAL) {
      throw new CodedResponseStatusException(
          HttpStatus.CONFLICT,
          "Only packages awaiting approval can be moderated.",
          ErrorCode.INVALID_STATE);
    }
    return servicePackage;
  }

  private void requireSameProvider(ServicePackage servicePackage, UUID providerId) {
    if (!servicePackage.getProviderId().equals(providerId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Provider profile does not own this package.");
    }
  }

  private void requireVersion(ServicePackage servicePackage, long expectedVersion) {
    if (servicePackage.getVersion() != expectedVersion) {
      throw conflict("Package version is stale.");
    }
  }

  private ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found.");
  }

  private ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
}
