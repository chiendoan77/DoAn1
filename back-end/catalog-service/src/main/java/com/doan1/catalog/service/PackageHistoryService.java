package com.doan1.catalog.service;

import com.doan1.catalog.dto.response.HistoryResponse;
import com.doan1.catalog.entity.PackageHistory;
import com.doan1.catalog.entity.ServicePackage;
import com.doan1.catalog.enums.HistoryAction;
import com.doan1.catalog.repository.PackageHistoryRepository;
import com.doan1.catalog.repository.ServicePackageRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PackageHistoryService {
  private final PackageHistoryRepository history;
  private final ServicePackageRepository packages;

  public PackageHistoryService(
      PackageHistoryRepository history, ServicePackageRepository packages) {
    this.history = history;
    this.packages = packages;
  }

  @Transactional(readOnly = true)
  public List<HistoryResponse> history(UUID packageId) {
    if (!packages.existsById(packageId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Package not found.");
    }
    return history.findAllByPackageIdOrderByCreatedAtAsc(packageId).stream()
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
            servicePackage.getId(), actorId, action, reason, servicePackage.getVersion()));
  }

  private boolean isAdminAction(HistoryAction action) {
    return action == HistoryAction.APPROVED
        || action == HistoryAction.REJECTED
        || action == HistoryAction.DEACTIVATED;
  }
}
