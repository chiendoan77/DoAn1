package com.doan1.catalog.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.catalog.dto.request.CreatePackageRequest;
import com.doan1.catalog.dto.request.UpdatePackageRequest;
import com.doan1.catalog.dto.response.HistoryResponse;
import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.entity.Category;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.enums.HistoryAction;
import com.doan1.catalog.enums.PackageStatus;
import com.doan1.catalog.repository.CategoryRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PackageWorkflowService {
  private final ServicePackageRepository packages;
  private final CategoryRepository categories;
  private final PackageHistoryService packageHistory;
  private final PackageEventOutboxService packageEvents;
  private final Clock clock;

  public PackageWorkflowService(
      ServicePackageRepository packages,
      CategoryRepository categories,
      PackageHistoryService packageHistory,
      PackageEventOutboxService packageEvents,
      Clock clock) {
    this.packages = packages;
    this.categories = categories;
    this.packageHistory = packageHistory;
    this.packageEvents = packageEvents;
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
    return PackageMapper.response(servicePackage);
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
    return PackageMapper.response(servicePackage);
  }

  @Transactional
  public void delete(UUID accountId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = ownedPackage(packageId, accountId);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.DRAFT
        && servicePackage.getStatus() != PackageStatus.REJECTED) {
      throw conflict("Only draft or rejected packages can be deleted.");
    }
    servicePackage.archive(clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, accountId, HistoryAction.DELETED, null);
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
    return PackageMapper.response(servicePackage);
  }

  @Transactional
  public PackageResponse approve(UUID adminId, UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = pendingPackage(packageId, expectedVersion);
    servicePackage.approve(clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, adminId, HistoryAction.APPROVED, null);
    packageEvents.enqueue("PackageApproved", servicePackage, adminId, null);
    return PackageMapper.response(servicePackage);
  }

  @Transactional
  public PackageResponse reject(UUID adminId, UUID packageId, String reason, long expectedVersion) {
    ServicePackage servicePackage = pendingPackage(packageId, expectedVersion);
    reason = reason.trim();
    servicePackage.reject(reason, clock.instant());
    packages.saveAndFlush(servicePackage);
    packageHistory.record(servicePackage, adminId, HistoryAction.REJECTED, reason);
    packageEvents.enqueue("PackageRejected", servicePackage, adminId, reason);
    return PackageMapper.response(servicePackage);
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
    return PackageMapper.response(servicePackage);
  }

  private Category activeCategory(String categoryId) {
    return categories
        .findById(categoryId)
        .filter(Category::isActive)
        .orElseThrow(
            () -> new BusinessException(ErrorCode.VALIDATION_FAILED, "Category is unavailable."));
  }

  private ServicePackage ownedPackage(UUID packageId, UUID accountId) {
    return packages.findByIdAndOwnerAccountId(packageId, accountId).orElseThrow(this::notFound);
  }

  private ServicePackage pendingPackage(UUID packageId, long expectedVersion) {
    ServicePackage servicePackage = packages.findById(packageId).orElseThrow(this::notFound);
    requireVersion(servicePackage, expectedVersion);
    if (servicePackage.getStatus() != PackageStatus.PENDING_APPROVAL) {
      throw new BusinessException(
          ErrorCode.INVALID_STATE, "Only packages awaiting approval can be moderated.");
    }
    return servicePackage;
  }

  private void requireSameProvider(ServicePackage servicePackage, UUID providerId) {
    if (!servicePackage.getProviderId().equals(providerId)) {
      throw new BusinessException(
          ErrorCode.FORBIDDEN, "Provider profile does not own this package.");
    }
  }

  private void requireVersion(ServicePackage servicePackage, long expectedVersion) {
    if (servicePackage.getVersion() != expectedVersion) {
      throw conflict("Package version is stale.");
    }
  }

  private BusinessException notFound() {
    return new BusinessException(ErrorCode.NOT_FOUND, "Package not found.");
  }

  private BusinessException conflict(String message) {
    return new BusinessException(ErrorCode.CONFLICT, message);
  }
}
