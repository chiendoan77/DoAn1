package com.doan1.profile.controller;

import com.doan1.api.PageResponse;
import com.doan1.profile.dto.request.ProviderApplicationRequest;
import com.doan1.profile.dto.request.ProviderDecisionRequest;
import com.doan1.profile.dto.request.ProviderCategoryDecisionRequest;
import com.doan1.profile.dto.request.ProviderCategoryRegistrationRequest;
import com.doan1.profile.dto.request.CustomerProfileRequest;
import com.doan1.profile.dto.response.CategoryResponse;
import com.doan1.profile.dto.response.ProviderResponse;
import com.doan1.profile.dto.response.OwnProviderProfileResponse;
import com.doan1.profile.dto.response.AdminProviderResponse;
import com.doan1.profile.dto.response.CategoryRequestResponse;
import com.doan1.profile.dto.response.ProfileImageUploadResponse;
import com.doan1.security.JwtPrincipalService;
import com.doan1.profile.service.ProfileService;
import com.doan1.profile.service.ProfileImageStorage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import com.doan1.profile.enums.ProviderCategoryStatus;

@RestController
@RequestMapping("/api")
public class ProfileController {
    private final ProfileService profiles;
    private final JwtPrincipalService principals;
    private final ProfileImageStorage imageStorage;

    public ProfileController(ProfileService profiles, JwtPrincipalService principals, ProfileImageStorage imageStorage) {
        this.profiles = profiles;
        this.principals = principals;
        this.imageStorage = imageStorage;
    }

    @PostMapping(value = "/customer/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileImageUploadResponse uploadCustomerAvatar(
            HttpServletRequest request, @RequestPart("file") MultipartFile file) {
        var principal = principals.requireRole(request, "CUSTOMER");
        return new ProfileImageUploadResponse(imageStorage.uploadCustomerAvatar(principal.accountId(), file));
    }

    @GetMapping("/customer/profile")
    public com.doan1.profile.dto.response.CustomerProfileResponse ownCustomerProfile(HttpServletRequest request) {
        return profiles.customerProfile(principals.requireRole(request, "CUSTOMER").accountId());
    }

    @PutMapping("/customer/profile")
    public com.doan1.profile.dto.response.CustomerProfileResponse updateCustomerProfile(
            HttpServletRequest request, @Valid @RequestBody CustomerProfileRequest input) {
        return profiles.updateCustomerProfile(
                principals.requireRole(request, "CUSTOMER").accountId(), input);
    }

    @GetMapping("/services/{categoryId}/providers")
    public List<ProviderResponse> providers(@PathVariable String categoryId,
            @RequestParam(defaultValue = "10") int limit) {
        return profiles.providers(categoryId, limit);
    }

    @GetMapping("/services/{categoryId}/providers/page")
    public PageResponse<ProviderResponse> providerPage(@PathVariable String categoryId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int limit) {
        return profiles.providerPage(categoryId, page, limit);
    }

    @GetMapping("/services/providers/search")
    public PageResponse<ProviderResponse> searchProviders(
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Double minRating,
            @RequestParam(defaultValue = "rating") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int limit) {
        return profiles.searchProviders(categoryId, q, minRating, sort, page, limit);
    }

    @GetMapping("/services/providers/{providerId}")
    public ProviderResponse provider(@PathVariable UUID providerId) { return profiles.provider(providerId); }

    @GetMapping("/services/{categoryId}/providers/{providerId}")
    public ProviderResponse providerForCategory(@PathVariable String categoryId, @PathVariable UUID providerId) {
        return profiles.providerForCategory(categoryId, providerId);
    }

    @PostMapping("/provider/applications")
    public OwnProviderProfileResponse apply(HttpServletRequest request,
            @Valid @RequestBody ProviderApplicationRequest input) {
        JwtPrincipalService.Principal principal = principals.requireRole(request, "PROVIDER");
        return profiles.apply(principal.accountId(), input);
    }

    @GetMapping("/provider/profile")
    public OwnProviderProfileResponse ownProfile(HttpServletRequest request) {
        return profiles.ownProfile(principals.requireRole(request, "PROVIDER").accountId());
    }

    @PostMapping(value = "/provider/profile/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileImageUploadResponse uploadProviderImage(
            HttpServletRequest request, @RequestPart("file") MultipartFile file) {
        var principal = principals.requireRole(request, "PROVIDER");
        profiles.requireActiveProviderAccount(principal.accountId());
        return new ProfileImageUploadResponse(imageStorage.uploadProviderImage(principal.accountId(), file));
    }

    @PutMapping("/provider/profile")
    public OwnProviderProfileResponse updateOwnProfile(HttpServletRequest request,
            @Valid @RequestBody ProviderApplicationRequest input) {
        return profiles.updateOwnProfile(principals.requireRole(request, "PROVIDER").accountId(), input);
    }

    @PostMapping("/provider/profile/categories")
    public OwnProviderProfileResponse registerCategories(HttpServletRequest request,
            @Valid @RequestBody ProviderCategoryRegistrationRequest input) {
        return profiles.registerCategories(principals.requireRole(request, "PROVIDER").accountId(), input);
    }

    @DeleteMapping("/provider/profile/categories/{categoryId}")
    public void withdrawCategory(HttpServletRequest request, @PathVariable String categoryId) {
        profiles.withdrawCategory(principals.requireRole(request, "PROVIDER").accountId(), categoryId);
    }

    @GetMapping("/admin/providers/pending")
    public List<ProviderResponse> pendingProviders(HttpServletRequest request) {
        principals.requireRole(request, "ADMIN");
        return profiles.pendingProviders();
    }

    @GetMapping("/admin/providers")
    public PageResponse<AdminProviderResponse> adminProviders(HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        principals.requireRole(request, "ADMIN");
        return profiles.adminProviders(page, size);
    }

    @GetMapping("/admin/providers/category-requests")
    public PageResponse<CategoryRequestResponse> categoryRequests(HttpServletRequest request,
            @RequestParam(defaultValue = "PENDING") ProviderCategoryStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        principals.requireRole(request, "ADMIN");
        return profiles.categoryRequests(status, page, size);
    }

    @PatchMapping("/admin/providers/{providerId}/categories/{categoryId}/approval")
    public CategoryResponse decideCategory(HttpServletRequest request, @PathVariable UUID providerId,
            @PathVariable String categoryId, @Valid @RequestBody ProviderCategoryDecisionRequest decision) {
        var admin = principals.requireRole(request, "ADMIN");
        return profiles.decideCategory(admin.accountId(), providerId, categoryId, decision);
    }

    @PatchMapping("/admin/providers/{providerId}/approval")
    public ProviderResponse decideProvider(HttpServletRequest request, @PathVariable UUID providerId,
            @Valid @RequestBody ProviderDecisionRequest decision) {
        var admin = principals.requireRole(request, "ADMIN");
        return profiles.decideProvider(admin.accountId(), providerId, decision);
    }

    @PostMapping("/admin/providers")
    public ProviderResponse adminCreateProvider(HttpServletRequest request,
            @Valid @RequestBody com.doan1.profile.dto.request.AdminCreateProviderRequest input) {
        var admin = principals.requireRole(request, "ADMIN");
        return profiles.adminCreateProvider(admin.accountId(), input);
    }

    @PostMapping(value = "/admin/providers/{identityAccountId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileImageUploadResponse uploadAdminProviderImage(HttpServletRequest request,
            @PathVariable UUID identityAccountId, @RequestPart("file") MultipartFile file) {
        principals.requireRole(request, "ADMIN");
        profiles.requireNewAdminProviderImageTarget(identityAccountId);
        return new ProfileImageUploadResponse(imageStorage.uploadProviderImage(identityAccountId, file));
    }

    @PatchMapping("/admin/providers/{providerId}/suspension")
    public void suspendProvider(HttpServletRequest request, @PathVariable UUID providerId,
            @RequestBody SuspensionRequest input) {
        var admin = principals.requireRole(request, "ADMIN");
        profiles.setSuspended(admin.accountId(), providerId, input.suspended());
    }

    public record SuspensionRequest(boolean suspended) {}
}
