package com.doan1.catalog.service;

import com.doan1.catalog.dto.response.PackageResponse;
import com.doan1.catalog.entity.Category;
import com.doan1.catalog.entity.ServicePackage;

final class PackageMapper {
  private PackageMapper() {}

  static PackageResponse response(ServicePackage servicePackage) {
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
}
