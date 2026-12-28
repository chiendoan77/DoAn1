package com.doan1.profile.repository;

import com.doan1.profile.dto.response.CategoryRequestResponse;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderCategoryStatus;
import com.doan1.profile.enums.ProviderStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, UUID> {
  long countByStatus(ProviderStatus status);

  @Query(
      """
      select count(c.categoryId) from ProviderProfile p join p.categories c
      where p.status = com.doan1.profile.enums.ProviderStatus.APPROVED
        and c.status = com.doan1.profile.enums.ProviderCategoryStatus.PENDING
      """)
  long countAdditionalCategoryRequests();

  @Query(
      """
            select distinct provider from ProviderProfile provider
            join provider.categories providerCategory
            where providerCategory.categoryId = :categoryId
              and providerCategory.status = :categoryStatus
              and provider.status = :status
              and provider.suspended = false
            order by provider.rating desc, provider.reviewCount desc, provider.fullName asc
            """)
  Page<ProviderProfile> findPublicByCategory(
      @Param("categoryId") String categoryId,
      @Param("categoryStatus") ProviderCategoryStatus categoryStatus,
      @Param("status") ProviderStatus status,
      Pageable pageable);

  @Query(
      """
            select distinct provider from ProviderProfile provider
            join provider.categories providerCategory
            where providerCategory.status = :categoryStatus
              and (:categoryId is null or providerCategory.categoryId = :categoryId)
              and provider.status = :status
              and provider.suspended = false
              and (:q is null or lower(provider.fullName) like lower(concat('%', :q, '%'))
                        or lower(provider.description) like lower(concat('%', :q, '%'))
                        or lower(provider.address) like lower(concat('%', :q, '%')))
              and (:minRating is null or provider.rating >= :minRating)
            """)
  Page<ProviderProfile> searchPublicProviders(
      @Param("categoryId") String categoryId,
      @Param("categoryStatus") ProviderCategoryStatus categoryStatus,
      @Param("q") String q,
      @Param("minRating") Double minRating,
      @Param("status") ProviderStatus status,
      Pageable pageable);

  @Query(
      """
            select new com.doan1.profile.dto.response.CategoryRequestResponse(
                provider.id, provider.fullName, provider.identityAccountId,
                providerCategory.categoryId, providerCategory.status,
                providerCategory.rejectionReason, providerCategory.requestedAt)
            from ProviderProfile provider
            join provider.categories providerCategory
            where providerCategory.status = :status
            order by providerCategory.requestedAt asc
            """)
  Page<CategoryRequestResponse> findCategoryRequests(
      @Param("status") ProviderCategoryStatus status, Pageable pageable);

  List<ProviderProfile> findByStatusOrderByCreatedAtAsc(ProviderStatus status);

  Optional<ProviderProfile> findByIdentityAccountId(UUID identityAccountId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select provider from ProviderProfile provider where provider.id = :id")
  Optional<ProviderProfile> findByIdForUpdate(@Param("id") UUID id);
}
