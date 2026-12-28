package com.doan1.catalog.repository;

import com.doan1.catalog.entity.ServicePackage;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ServicePackageRepository
    extends JpaRepository<ServicePackage, UUID>, JpaSpecificationExecutor<ServicePackage> {
  long countByStatus(com.doan1.catalog.enums.PackageStatus status);

  Optional<ServicePackage> findByIdAndOwnerAccountId(UUID id, UUID ownerAccountId);
}
