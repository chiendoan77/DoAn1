package com.doan1.catalog.service;

import com.doan1.api.PageResponse;
import com.doan1.catalog.dto.request.CreatePackageRequest;
import com.doan1.catalog.dto.request.UpdatePackageRequest;
import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.enums.PackageStatus;
import com.doan1.catalog.port.ProviderEligibility;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProviderPackageService {
  private final ProviderEligibility eligibility;
  private final PackageWorkflowService workflow;
  private final PackageQueryService queries;

  public ProviderPackageService(
      ProviderEligibility eligibility,
      PackageWorkflowService workflow,
      PackageQueryService queries) {
    this.eligibility = eligibility;
    this.workflow = workflow;
    this.queries = queries;
  }

  public PackageResponse create(UUID accountId, CreatePackageRequest request) {
    UUID providerId = eligibility.requireEligibleProvider(accountId, request.categoryId());
    return workflow.create(accountId, providerId, request);
  }

  public PageResponse<PackageResponse> list(
      UUID accountId, int page, int size, String sort, String direction) {
    return queries.providerPackages(accountId, page, size, sort, direction);
  }

  public PackageResponse get(UUID accountId, UUID packageId) {
    return queries.providerPackage(accountId, packageId);
  }

  public PackageResponse update(UUID accountId, UUID packageId, UpdatePackageRequest request) {
    PackageResponse existing = queries.providerPackage(accountId, packageId);
    UUID providerId =
        existing.status() == PackageStatus.APPROVED
            ? eligibility.requireEligibleProvider(accountId, request.categoryId())
            : null;
    return workflow.update(accountId, providerId, packageId, request);
  }

  public void delete(UUID accountId, UUID packageId, long expectedVersion) {
    workflow.delete(accountId, packageId, expectedVersion);
  }

  public PackageResponse submit(UUID accountId, UUID packageId, long expectedVersion) {
    PackageResponse existing = queries.providerPackage(accountId, packageId);
    UUID providerId = eligibility.requireEligibleProvider(accountId, existing.categoryId());
    return workflow.submit(accountId, providerId, packageId, expectedVersion);
  }
}
