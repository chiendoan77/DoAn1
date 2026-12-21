package com.doan1.profile.service;

import com.doan1.api.PageResponse;
import com.doan1.profile.dto.request.CustomerProfileRequest;
import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.request.ProviderCategoryDecisionRequest;
import com.doan1.profile.dto.request.ProviderCategoryRegistrationRequest;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.CategoryRequestResponse;
import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.CustomerProfileResponse;
import com.doan1.profile.dto.response.InternalProviderResponse;
import com.doan1.profile.dto.response.OwnProviderProfileResponse;
import com.doan1.profile.dto.response.ProviderEligibilityResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.enums.ProviderCategoryStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {
  private final CustomerProfileService customerProfiles;
  private final ProviderProfileService providerProfiles;
  private final ProviderCategoryService providerCategories;

  public ProfileService(
      CustomerProfileService customerProfiles,
      ProviderProfileService providerProfiles,
      ProviderCategoryService providerCategories) {
    this.customerProfiles = customerProfiles;
    this.providerProfiles = providerProfiles;
    this.providerCategories = providerCategories;
  }

  public CustomerProfileResponse customerProfile(UUID accountId) {
    return customerProfiles.customerProfile(accountId);
  }

  public CustomerProfileResponse updateCustomerProfile(
      UUID accountId, CustomerProfileRequest input) {
    return customerProfiles.updateCustomerProfile(accountId, input);
  }

  public List<ProviderResponse> providers(String categoryId, int limit) {
    return providerProfiles.providers(categoryId, limit);
  }

  public PageResponse<ProviderResponse> providerPage(String categoryId, int page, int limit) {
    return providerProfiles.providerPage(categoryId, page, limit);
  }

  public PageResponse<ProviderResponse> searchProviders(
      String categoryId, String q, Double minRating, String sort, int page, int limit) {
    return providerProfiles.searchProviders(categoryId, q, minRating, sort, page, limit);
  }

  public ProviderResponse provider(UUID providerId) {
    return providerProfiles.provider(providerId);
  }

  public ProviderResponse providerForCategory(String categoryId, UUID providerId) {
    return providerProfiles.providerForCategory(categoryId, providerId);
  }

  public InternalProviderResponse internalProvider(UUID providerId, String categoryId) {
    return providerProfiles.internalProvider(providerId, categoryId);
  }

  public OwnProviderProfileResponse apply(UUID accountId, ProviderApplicationRequest input) {
    return providerProfiles.apply(accountId, input);
  }

  public OwnProviderProfileResponse ownProfile(UUID accountId) {
    return providerProfiles.ownProfile(accountId);
  }

  public OwnProviderProfileResponse updateOwnProfile(
      UUID accountId, ProviderApplicationRequest input) {
    return providerProfiles.updateOwnProfile(accountId, input);
  }

  public OwnProviderProfileResponse registerCategories(
      UUID accountId, ProviderCategoryRegistrationRequest input) {
    return providerCategories.registerCategories(accountId, input);
  }

  public void withdrawCategory(UUID accountId, String categoryId) {
    providerCategories.withdrawCategory(accountId, categoryId);
  }

  public PageResponse<CategoryRequestResponse> categoryRequests(
      ProviderCategoryStatus status, int page, int size) {
    return providerCategories.categoryRequests(status, page, size);
  }

  public CategoryResponse decideCategory(
      UUID adminId, UUID providerId, String categoryId, ProviderCategoryDecisionRequest decision) {
    return providerCategories.decideCategory(adminId, providerId, categoryId, decision);
  }

  public List<ProviderResponse> pendingProviders() {
    return providerProfiles.pendingProviders();
  }

  public PageResponse<AdminProviderResponse> adminProviders(int page, int size) {
    return providerProfiles.adminProviders(page, size);
  }

  public ProviderResponse decideProvider(UUID adminId, UUID id, ProviderDecisionRequest decision) {
    return providerProfiles.decideProvider(adminId, id, decision);
  }

  public ProviderResponse adminCreateProvider(
      UUID adminId, com.doan1.profile.dto.request.AdminCreateProviderRequest input) {
    return providerProfiles.adminCreateProvider(adminId, input);
  }

  public void requireNewAdminProviderImageTarget(UUID identityAccountId) {
    providerProfiles.requireNewAdminProviderImageTarget(identityAccountId);
  }

  public void requireActiveProviderAccount(UUID accountId) {
    providerProfiles.requireActiveProviderAccount(accountId);
  }

  public ProviderEligibilityResponse eligibility(UUID accountId, String categoryId) {
    return providerProfiles.eligibility(accountId, categoryId);
  }

  public void addRatingReview(UUID reviewId, UUID providerId, int rating) {
    providerProfiles.addRatingReview(reviewId, providerId, rating);
  }

  public void setRatingReviewVisibility(
      UUID reviewId, UUID providerId, int rating, boolean hidden) {
    providerProfiles.setRatingReviewVisibility(reviewId, providerId, rating, hidden);
  }

  public int republishSuspensionState() {
    return providerProfiles.republishSuspensionState();
  }

  public void setSuspended(UUID adminId, UUID id, boolean suspended) {
    providerProfiles.setSuspended(adminId, id, suspended);
  }
}
