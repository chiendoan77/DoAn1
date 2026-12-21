package com.doan1.catalog.repository;

import com.doan1.catalog.entity.ProviderSuspension;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderSuspensionRepository extends JpaRepository<ProviderSuspension, UUID> {
  boolean existsByProviderIdAndSuspendedTrue(UUID providerId);
}
