package com.doan1.catalog.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.catalog.dto.response.HistoryResponse;
import com.doan1.catalog.entity.PackageHistory;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.enums.HistoryAction;
import com.doan1.catalog.repository.PackageHistoryRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PackageHistoryService {
  private final PackageHistoryRepository history;
  private final ServicePackageRepository packages;
  private final Clock clock;

  public PackageHistoryService(
      PackageHistoryRepository history, ServicePackageRepository packages, Clock clock) {
    this.history = history;
    this.packages = packages;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<HistoryResponse> history(UUID packageId) {
    var entries = history.findAllByPackageIdOrderByCreatedAtAsc(packageId);
    // Archived rows are hidden by Hibernate. Older hard deletes also retain their audit trail.
    if (entries.stream().noneMatch(item -> item.getAction() == HistoryAction.DELETED)
        && !packages.existsById(packageId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "Package not found.");
    }
    return entries.stream()
        .map(
            item ->
                new HistoryResponse(
                    item.getId(),
                    item.getPackageId(),
                    item.getActorId(),
                    isAdminAction(item.getAction()) ? item.getActorId() : null,
                    item.getAction(),
                    item.getReason(),
                    item.getPackageVersion(),
                    item.getCreatedAt()))
        .toList();
  }

  public void record(
      ServicePackage servicePackage, UUID actorId, HistoryAction action, String reason) {
    history.save(
        new PackageHistory(
            servicePackage.getId(),
            actorId,
            action,
            reason,
            servicePackage.getVersion(),
            clock.instant()));
  }

  private boolean isAdminAction(HistoryAction action) {
    return action == HistoryAction.APPROVED
        || action == HistoryAction.REJECTED
        || action == HistoryAction.DEACTIVATED;
  }
}
