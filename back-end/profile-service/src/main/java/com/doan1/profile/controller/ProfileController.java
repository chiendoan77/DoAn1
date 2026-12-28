package com.doan1.profile.controller;

import com.doan1.api.PageResponse;
import com.doan1.profile.dto.request.CustomerProfileRequest;
import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.request.ProviderCategoryDecisionRequest;
import com.doan1.profile.dto.request.ProviderCategoryRegistrationRequest;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.CategoryRequestResponse;
import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.OwnProviderProfileResponse;
import com.doan1.profile.dto.response.ProfileImageUploadResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.dto.response.RatingReconciliationResponse;
import com.doan1.profile.enums.ProviderCategoryStatus;
import com.doan1.profile.service.CustomerProfileService;
import com.doan1.profile.service.ProviderAdministrationService;
import com.doan1.profile.service.ProviderCategoryService;
import com.doan1.profile.service.ProviderDiscoveryService;
import com.doan1.profile.service.ProviderProfileService;
import com.doan1.profile.service.RatingReconciliationService;
import com.doan1.profile.storage.ProfileImageStorage;
import com.doan1.security.JwtPrincipalService;
import com.doan1.security.RequiresRole;
import com.doan1.security.Roles;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class ProfileController {
  private final CustomerProfileService customerProfiles;
  private final ProviderProfileService providerProfiles;
  private final ProviderAdministrationService administration;
  private final ProviderDiscoveryService discovery;
  private final ProviderCategoryService providerCategories;
  private final JwtPrincipalService principals;
  private final ProfileImageStorage imageStorage;
  private final RatingReconciliationService ratingReconciliation;

  public ProfileController(
      CustomerProfileService customerProfiles,
      ProviderProfileService providerProfiles,
      ProviderAdministrationService administration,
      ProviderDiscoveryService discovery,
      ProviderCategoryService providerCategories,
      JwtPrincipalService principals,
      ProfileImageStorage imageStorage,
      RatingReconciliationService ratingReconciliation) {
    this.customerProfiles = customerProfiles;
    this.providerProfiles = providerProfiles;
    this.administration = administration;
    this.discovery = discovery;
    this.providerCategories = providerCategories;
    this.principals = principals;
    this.imageStorage = imageStorage;
    this.ratingReconciliation = ratingReconciliation;
  }

  @PostMapping(value = "/customer/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresRole(Roles.CUSTOMER)
  public ProfileImageUploadResponse uploadCustomerAvatar(
      HttpServletRequest request, @RequestPart("file") MultipartFile file) {
    var principal = principals.current(request);
    return new ProfileImageUploadResponse(
        imageStorage.uploadCustomerAvatar(principal.accountId(), file));
  }

  @GetMapping("/customer/profile")
  @RequiresRole(Roles.CUSTOMER)
  public com.doan1.profile.dto.response.CustomerProfileResponse ownCustomerProfile(
      HttpServletRequest request) {
    return customerProfiles.customerProfile(principals.current(request).accountId());
  }

  @PutMapping("/customer/profile")
  @RequiresRole(Roles.CUSTOMER)
  public com.doan1.profile.dto.response.CustomerProfileResponse updateCustomerProfile(
      HttpServletRequest request, @Valid @RequestBody CustomerProfileRequest input) {
    return customerProfiles.updateCustomerProfile(principals.current(request).accountId(), input);
  }

  @GetMapping("/services/{categoryId}/providers")
  public List<ProviderResponse> providers(
      @PathVariable String categoryId, @RequestParam(defaultValue = "10") int limit) {
    return discovery.providers(categoryId, limit);
  }

  @GetMapping("/services/{categoryId}/providers/page")
  public PageResponse<ProviderResponse> providerPage(
      @PathVariable String categoryId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int limit) {
    return discovery.providerPage(categoryId, page, limit);
  }

  @GetMapping("/services/providers/search")
  public PageResponse<ProviderResponse> searchProviders(
      @RequestParam(required = false) String categoryId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) Double minRating,
      @RequestParam(defaultValue = "rating") String sort,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int limit) {
    return discovery.searchProviders(categoryId, q, minRating, sort, page, limit);
  }

  @GetMapping("/services/providers/{providerId}")
  public ProviderResponse provider(@PathVariable UUID providerId) {
    return discovery.provider(providerId);
  }

  @GetMapping("/services/{categoryId}/providers/{providerId}")
  public ProviderResponse providerForCategory(
      @PathVariable String categoryId, @PathVariable UUID providerId) {
    return discovery.providerForCategory(categoryId, providerId);
  }

  @PostMapping("/provider/applications")
  @RequiresRole(Roles.PROVIDER)
  public OwnProviderProfileResponse apply(
      HttpServletRequest request, @Valid @RequestBody ProviderApplicationRequest input) {
    var principal = principals.current(request);
    return providerProfiles.apply(principal.accountId(), input);
  }

  @GetMapping("/provider/profile")
  @RequiresRole(Roles.PROVIDER)
  public OwnProviderProfileResponse ownProfile(HttpServletRequest request) {
    return providerProfiles.ownProfile(principals.current(request).accountId());
  }

  @PostMapping(value = "/provider/profile/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresRole(Roles.PROVIDER)
  public ProfileImageUploadResponse uploadProviderImage(
      HttpServletRequest request, @RequestPart("file") MultipartFile file) {
    var principal = principals.current(request);
    providerProfiles.requireActiveProviderAccount(principal.accountId());
    providerProfiles.requireNotSuspendedProvider(principal.accountId());
    return new ProfileImageUploadResponse(
        imageStorage.uploadProviderImage(principal.accountId(), file));
  }

  @PutMapping("/provider/profile")
  @RequiresRole(Roles.PROVIDER)
  public OwnProviderProfileResponse updateOwnProfile(
      HttpServletRequest request, @Valid @RequestBody ProviderApplicationRequest input) {
    var accountId = principals.current(request).accountId();
    providerProfiles.requireNotSuspendedProvider(accountId);
    return providerProfiles.updateOwnProfile(accountId, input);
  }

  @PostMapping("/provider/profile/categories")
  @RequiresRole(Roles.PROVIDER)
  public OwnProviderProfileResponse registerCategories(
      HttpServletRequest request, @Valid @RequestBody ProviderCategoryRegistrationRequest input) {
    var accountId = principals.current(request).accountId();
    providerProfiles.requireNotSuspendedProvider(accountId);
    return providerCategories.registerCategories(accountId, input);
  }

  @DeleteMapping("/provider/profile/categories/{categoryId}")
  @RequiresRole(Roles.PROVIDER)
  public void withdrawCategory(HttpServletRequest request, @PathVariable String categoryId) {
    providerCategories.withdrawCategory(principals.current(request).accountId(), categoryId);
  }

  @GetMapping("/admin/providers/pending-counts")
  @RequiresRole(Roles.ADMIN)
  public ProviderAdministrationService.PendingCounts pendingCounts() {
    return administration.pendingCounts();
  }

  @GetMapping("/admin/providers/pending")
  @RequiresRole(Roles.ADMIN)
  public List<ProviderResponse> pendingProviders(HttpServletRequest request) {
    return administration.pendingProviders();
  }

  @GetMapping("/admin/providers")
  @RequiresRole(Roles.ADMIN)
  public PageResponse<AdminProviderResponse> adminProviders(
      HttpServletRequest request,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return administration.adminProviders(page, size);
  }

  @GetMapping("/admin/providers/category-requests")
  @RequiresRole(Roles.ADMIN)
  public PageResponse<CategoryRequestResponse> categoryRequests(
      HttpServletRequest request,
      @RequestParam(defaultValue = "PENDING") ProviderCategoryStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return providerCategories.categoryRequests(status, page, size);
  }

  @PatchMapping("/admin/providers/{providerId}/categories/{categoryId}/approval")
  @RequiresRole(Roles.ADMIN)
  public CategoryResponse decideCategory(
      HttpServletRequest request,
      @PathVariable UUID providerId,
      @PathVariable String categoryId,
      @Valid @RequestBody ProviderCategoryDecisionRequest decision) {
    var admin = principals.current(request);
    return providerCategories.decideCategory(admin.accountId(), providerId, categoryId, decision);
  }

  @PatchMapping("/admin/providers/{providerId}/approval")
  @RequiresRole(Roles.ADMIN)
  public ProviderResponse decideProvider(
      HttpServletRequest request,
      @PathVariable UUID providerId,
      @Valid @RequestBody ProviderDecisionRequest decision) {
    var admin = principals.current(request);
    return administration.decideProvider(admin.accountId(), providerId, decision);
  }

  @PostMapping("/admin/providers")
  @RequiresRole(Roles.ADMIN)
  public ProviderResponse adminCreateProvider(
      HttpServletRequest request,
      @Valid @RequestBody com.doan1.profile.dto.request.AdminCreateProviderRequest input) {
    var admin = principals.current(request);
    return administration.adminCreateProvider(admin.accountId(), input);
  }

  @PostMapping(
      value = "/admin/providers/{identityAccountId}/image",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresRole(Roles.ADMIN)
  public ProfileImageUploadResponse uploadAdminProviderImage(
      HttpServletRequest request,
      @PathVariable UUID identityAccountId,
      @RequestPart("file") MultipartFile file) {
    administration.requireNewAdminProviderImageTarget(identityAccountId);
    return new ProfileImageUploadResponse(
        imageStorage.uploadProviderImage(identityAccountId, file));
  }

  @PostMapping("/admin/providers/reconciliation")
  @RequiresRole(Roles.ADMIN)
  public RatingReconciliationResponse reconcileRatings() {
    return ratingReconciliation.reconcile();
  }

  @PatchMapping("/admin/providers/{providerId}/suspension")
  @RequiresRole(Roles.ADMIN)
  public void suspendProvider(
      HttpServletRequest request,
      @PathVariable UUID providerId,
      @RequestBody SuspensionRequest input) {
    var admin = principals.current(request);
    administration.setSuspended(admin.accountId(), providerId, input.suspended());
  }

  public record SuspensionRequest(boolean suspended) {}
}
