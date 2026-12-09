package com.doan1.profile;

import com.doan1.profile.client.IdentityAccountClient;
import com.doan1.profile.client.CatalogCategoryClient;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.profile.repository.CustomerProfileRepository;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
import com.doan1.profile.service.ProfileImageStorage;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.List;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:profile;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "app.outbox.enabled=false",
        "service.api-keys.booking=booking-internal-key-for-profile-tests",
        "service.api-keys.catalog=catalog-internal-key-for-profile-tests",
        "services.catalog.api-key=profile-catalog-internal-key-for-profile-tests",
        "service.api-keys.review=review-internal-key-for-profile-tests"
})
@AutoConfigureMockMvc
class ProfileServiceApplicationTests {
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        JwtTestKeys.registerPublicKey(registry);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ProviderProfileRepository providers;
    @Autowired private CustomerProfileRepository customers;
    @Autowired private com.doan1.profile.repository.AdminAuditLogRepository auditLogs;
    @Autowired private ProfileOutboxEventRepository outboxEvents;
    @MockBean private IdentityAccountClient identity;
    @MockBean private CatalogCategoryClient catalogCategories;
    @MockBean private ProfileImageStorage imageStorage;

    @BeforeEach
    void clearProfiles() {
        reset(imageStorage);
        providers.deleteAll();
        customers.deleteAll();
        auditLogs.deleteAll();
        outboxEvents.deleteAll();
        org.mockito.Mockito.when(catalogCategories.requireActiveCategory(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> new CatalogCategoryClient.CategoryDetails(
                        invocation.getArgument(0), invocation.getArgument(0), true));
    }

    @Test
    void customerCanUploadOwnAvatar() throws Exception {
        UUID customerId = UUID.randomUUID();
        MockMultipartFile image = new MockMultipartFile(
                        "file", "avatar.png", "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        String imageUrl = "https://images.example.com/customers/avatar";
        when(imageStorage.uploadCustomerAvatar(eq(customerId), any())).thenReturn(imageUrl);

        mockMvc.perform(multipart("/api/customer/profile/avatar")
                                .file(image)
                                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.imageUrl", is(imageUrl)));

        verify(imageStorage).uploadCustomerAvatar(eq(customerId), any());
    }

    @Test
    void providerCannotUploadCustomerAvatar() throws Exception {
        mockMvc.perform(multipart("/api/customer/profile/avatar")
                                .file(new MockMultipartFile("file", "avatar.png", "image/png", new byte[] {1}))
                                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "PROVIDER")))
                        .andExpect(status().isForbidden());

        verifyNoInteractions(imageStorage);
    }

    @Test
    void inactiveProviderCannotUploadProfileImage() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(identity.isActive(accountId)).thenReturn(false);

        mockMvc.perform(multipart("/api/provider/profile/image")
                        .file(new MockMultipartFile("file", "provider.png", "image/png", new byte[] {1}))
                        .header("Authorization", "Bearer " + token(accountId, "PROVIDER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(imageStorage);
    }

    @Test
    void adminCanUploadImageOnlyForActiveAccountWithoutProviderProfile() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(identity.isActive(accountId)).thenReturn(true);
        when(imageStorage.uploadProviderImage(eq(accountId), any()))
                        .thenReturn("https://images.example.com/providers/profile");

        mockMvc.perform(multipart("/api/admin/providers/" + accountId + "/image")
                                .file(new MockMultipartFile("file", "provider.png", "image/png", new byte[] {1}))
                                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.imageUrl", is("https://images.example.com/providers/profile")));

        verify(imageStorage).uploadProviderImage(eq(accountId), any());
    }

    @Test
    void providerCannotApplyWhenIdentityAccountIsSuspended() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(identity.isActive(accountId)).thenReturn(false);
        mockMvc.perform(post("/api/provider/applications")
                        .header("Authorization", "Bearer " + token(accountId, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Nguyễn An","phoneNumber":"0901234567",
                                 "categoryIds":["cleaning"],"address":"Hà Nội",
                                 "imageUrl":"https://example.com/image.jpg","description":"Dịch vụ"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void providerCanApplyAndReadOwnProfileWithContactDetails() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        String providerToken = "Bearer " + token(owner, "PROVIDER");

        mockMvc.perform(post("/api/provider/applications")
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Nguyễn An","phoneNumber":"0901234567",
                                 "categoryIds":["cleaning"],"address":"Hà Nội",
                                 "imageUrl":"https://example.com/image.jpg","description":"Dịch vụ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Nguyễn An")))
                .andExpect(jsonPath("$.phoneNumber", is("0901234567")))
                .andExpect(jsonPath("$.status", is("PENDING")));

        mockMvc.perform(get("/api/provider/profile").header("Authorization", providerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber", is("0901234567")));
    }

    @Test
    void providerPhoneIsNotReturnedByPublicProfileEndpoint() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Nguyễn An", "0901234567",
                Set.of("repair"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        String providerToken = "Bearer " + token(owner, "PROVIDER");

        mockMvc.perform(get("/api/provider/profile").header("Authorization", providerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber", is("0901234567")));

        mockMvc.perform(get("/api/services/repair/providers/" + profile.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());
    }

    @Test
    void publicProviderLookupHidesUnapprovedAndSuspendedProfiles() throws Exception {
        UUID owner = UUID.randomUUID();
        ProviderProfile pending = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.PENDING));
        mockMvc.perform(get("/api/services/cleaning/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").doesNotExist());

        pending.setStatus(ProviderStatus.APPROVED);
        pending.setSuspended(true);
        providers.save(pending);
        mockMvc.perform(get("/api/services/cleaning/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").doesNotExist());
    }

    @Test
    void adminCanListAllProvidersWithSuspensionStateAndPagination() throws Exception {
        ProviderProfile active = providers.save(new ProviderProfile(UUID.randomUUID(), "Provider Active",
                Set.of("cleaning"), "Hà Nội", "https://example.com/active.jpg", "Mô tả",
                ProviderStatus.APPROVED));
        ProviderProfile suspended = new ProviderProfile(UUID.randomUUID(), "Provider Suspended",
                Set.of("repair"), "Hồ Chí Minh", "https://example.com/suspended.jpg", "Mô tả",
                ProviderStatus.APPROVED);
        suspended.setSuspended(true);
        providers.save(suspended);

        mockMvc.perform(get("/api/admin/providers?page=0&size=20")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(2)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.totalPages", is(1)))
                .andExpect(content().string(containsString(active.getId().toString())))
                .andExpect(content().string(containsString(suspended.getId().toString())))
                .andExpect(content().string(containsString("\"suspended\":true")));

        mockMvc.perform(get("/api/admin/providers?page=0&size=20")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicProviderPagesIncludeApprovedProfilesBeyondTheFirstTen() throws Exception {
        for (int index = 0; index < 11; index++) {
            providers.save(new ProviderProfile(UUID.randomUUID(), "Provider %02d".formatted(index),
                    Set.of("repair"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                    ProviderStatus.APPROVED));
        }

        mockMvc.perform(get("/api/services/repair/providers/page").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(10)))
                .andExpect(jsonPath("$.totalElements", is(11)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.number", is(0)));

        mockMvc.perform(get("/api/services/repair/providers/page").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(1)))
                .andExpect(jsonPath("$.content[0].fullName", is("Provider 10")))
                .andExpect(jsonPath("$.number", is(1)));
    }

    @Test
    void publicProviderPageAllowsTwelveAndCapsLargerRequestsAtTwelve() throws Exception {
        for (int index = 0; index < 25; index++) {
            providers.save(new ProviderProfile(UUID.randomUUID(), "Provider %02d".formatted(index),
                    Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                    ProviderStatus.APPROVED));
        }

        mockMvc.perform(get("/api/services/cleaning/providers/page")
                        .param("page", "0")
                        .param("limit", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(12)))
                .andExpect(jsonPath("$.size", is(12)))
                .andExpect(jsonPath("$.totalElements", is(25)))
                .andExpect(jsonPath("$.totalPages", is(3)));

        mockMvc.perform(get("/api/services/cleaning/providers/page")
                        .param("page", "0")
                        .param("limit", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(12)))
                .andExpect(jsonPath("$.size", is(12)));
    }

    @Test
    void catalogEligibilityRequiresActiveAccountAndApprovedProfile() throws Exception {
        UUID owner = UUID.randomUUID();
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        when(identity.isActive(owner)).thenReturn(true);
        mockMvc.perform(get("/internal/profiles/providers/" + owner + "/eligibility")
                        .param("categoryId", "cleaning")
                        .header("X-Service-Api-Key", "catalog-internal-key-for-profile-tests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(true)))
                .andExpect(jsonPath("$.providerId", is(profile.getId().toString())));
    }

    @Test
    void catalogEligibilityIsCheckedForTheRequestedApprovedCategory() throws Exception {
        UUID owner = UUID.randomUUID();
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        profile.requestCategory("repair");
        providers.save(profile);
        when(identity.isActive(owner)).thenReturn(true);
        String path = "/internal/profiles/providers/" + owner + "/eligibility";
        String apiKey = "catalog-internal-key-for-profile-tests";

        mockMvc.perform(get(path)
                        .header("X-Service-Api-Key", apiKey)
                        .param("categoryId", "cleaning"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(true)));
        mockMvc.perform(get(path)
                        .header("X-Service-Api-Key", apiKey)
                        .param("categoryId", "repair"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible", is(false)));
    }

    @Test
    void reviewRatingUpdateIsIdempotent() throws Exception {
        UUID owner = UUID.randomUUID();
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        UUID reviewId = UUID.randomUUID();
        String path = "/internal/profiles/providers/" + profile.getId() + "/rating-reviews";
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post(path)
                            .header("X-Service-Api-Key", "review-internal-key-for-profile-tests")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"reviewId":"%s","rating":5}
                                    """.formatted(reviewId)))
                    .andExpect(status().isOk());
        }
        ProviderProfile updated = providers.findById(profile.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(1, updated.getReviewCount());
        org.junit.jupiter.api.Assertions.assertEquals(5.0, updated.getRating());
    }

    @Test
    void customerCanCreateAndReadOwnProfile() throws Exception {
        UUID customerId = UUID.randomUUID();
        String authorization = "Bearer " + token(customerId, "CUSTOMER");

        mockMvc.perform(get("/api/customer/profile").header("Authorization", authorization))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/customer/profile")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Khách hàng","phoneNumber":"0901234567",
                                 "defaultAddress":"Quận 1, TP. Hồ Chí Minh",
                                 "avatarUrl":"https://example.com/avatar.jpg"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName", is("Khách hàng")))
                .andExpect(jsonPath("$.defaultAddress", is("Quận 1, TP. Hồ Chí Minh")))
                .andExpect(jsonPath("$.avatarUrl", is("https://example.com/avatar.jpg")));

        mockMvc.perform(get("/api/customer/profile").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber", is("0901234567")))
                .andExpect(jsonPath("$.avatarUrl", is("https://example.com/avatar.jpg")));
    }

    @Test
    void adminCanRejectProviderWithReasonAndUpdatingProfileClearsReason() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Thợ Điện Lạnh", "0901234567",
                Set.of("repair"), "Hà Nội", "https://example.com/image.jpg", "Sửa chữa",
                ProviderStatus.PENDING));

        UUID adminId = UUID.randomUUID();
        String adminToken = "Bearer " + token(adminId, "ADMIN");
        String providerToken = "Bearer " + token(owner, "PROVIDER");

        // Admin rejects with reason
        mockMvc.perform(patch("/api/admin/providers/" + profile.getId() + "/approval")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"approved":false,"reason":"Thiếu chứng chỉ hành nghề"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")))
                .andExpect(jsonPath("$.rejectionReason", is("Thiếu chứng chỉ hành nghề")));

        // Provider views own profile and sees reason
        mockMvc.perform(get("/api/provider/profile")
                        .header("Authorization", providerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")))
                .andExpect(jsonPath("$.rejectionReason", is("Thiếu chứng chỉ hành nghề")));

        // Provider updates profile -> becomes PENDING and rejectionReason cleared
        mockMvc.perform(put("/api/provider/profile")
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Thợ Điện Lạnh Mới","phoneNumber":"0987654321",
                                 "categoryIds":["repair"],"address":"Hà Nội mới",
                                 "imageUrl":"https://example.com/new.jpg","description":"Đã bổ sung chứng chỉ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Thợ Điện Lạnh Mới")))
                .andExpect(jsonPath("$.phoneNumber", is("0987654321")))
                .andExpect(jsonPath("$.imageUrl", is("https://example.com/new.jpg")))
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.rejectionReason").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void approvingProviderPersistsDecisionEventToOutbox() throws Exception {
        UUID owner = UUID.randomUUID();
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Nhà cung cấp",
                "0901234567", Set.of("repair"), "Hà Nội", "https://example.com/image.jpg",
                "Sửa chữa", ProviderStatus.PENDING));
        String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

        mockMvc.perform(patch("/api/admin/providers/" + profile.getId() + "/approval")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APPROVED")));

        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEvents.count());
        var event = outboxEvents.findAll().get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ProviderApproved", event.getEventType());
        org.junit.jupiter.api.Assertions.assertEquals("profile.provider.approved", event.getRoutingKey());
        org.junit.jupiter.api.Assertions.assertTrue(event.getPayload().contains(owner.toString()));
    }

    @Test
    void searchProvidersSupportsKeywordAndMinRating() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile p1 = new ProviderProfile(owner, "Điện Lạnh Bách Khoa",
                Set.of("repair"), "Hà Nội", "https://example.com/p1.jpg", "Chuyên sửa máy giặt điều hòa",
                ProviderStatus.APPROVED);
        p1.setRatingAndReviewCount(5.0, 10);
        providers.save(p1);

        mockMvc.perform(get("/api/services/providers/search")
                        .param("q", "Bách Khoa")
                        .param("minRating", "4.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(1)))
                .andExpect(jsonPath("$.content[0].fullName", is("Điện Lạnh Bách Khoa")));

        mockMvc.perform(get("/api/services/providers/search")
                        .param("q", "Không tồn tại"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", is(0)));
    }

    @Test
    void searchProvidersAppliesSortBeforePagination() throws Exception {
        ProviderProfile higherRated = new ProviderProfile(UUID.randomUUID(), "Điện lạnh Bách Khoa",
                Set.of("repair"), "Hà Nội", "https://example.com/a.jpg", "Sửa chữa",
                ProviderStatus.APPROVED);
        higherRated.setRatingAndReviewCount(5.0, 10);
        ProviderProfile moreReviewed = new ProviderProfile(UUID.randomUUID(), "An Phát",
                Set.of("repair"), "Hà Nội", "https://example.com/b.jpg", "Sửa chữa",
                ProviderStatus.APPROVED);
        moreReviewed.setRatingAndReviewCount(4.8, 20);
        providers.saveAll(List.of(higherRated, moreReviewed));

        mockMvc.perform(get("/api/services/providers/search")
                        .param("categoryId", "repair")
                        .param("sort", "reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fullName", is("An Phát")));

        mockMvc.perform(get("/api/services/providers/search")
                        .param("categoryId", "repair")
                        .param("sort", "rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fullName", is("Điện lạnh Bách Khoa")));
    }

    @Test
    void adminCanCreateProviderProfileDirectly() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(identity.isActive(accountId)).thenReturn(true);

        UUID adminId = UUID.randomUUID();
        String adminToken = "Bearer " + token(adminId, "ADMIN");

        mockMvc.perform(post("/api/admin/providers")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "identityAccountId": "%s",
                                  "fullName": "Thợ Do Admin Tạo",
                                  "categoryIds": ["cleaning"],
                                  "address": "TP. Hồ Chí Minh",
                                  "imageUrl": "https://example.com/admin-created.jpg",
                                  "description": "Hồ sơ do Admin tạo hộ"
                                }
                                """.formatted(accountId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APPROVED")))
                .andExpect(jsonPath("$.fullName", is("Thợ Do Admin Tạo")));
    }

    @Test
    void approvedProviderCanRequestFiveCategoriesAndTheyRemainPendingUntilAdminApproval() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        String providerToken = "Bearer " + token(owner, "PROVIDER");
        String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

        mockMvc.perform(post("/api/provider/profile/categories")
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["repair","plumbing","hvac","electrical","painting"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APPROVED")))
                .andExpect(jsonPath("$.categories.length()", is(6)))
                .andExpect(content().string(containsString("\"id\":\"repair\",\"status\":\"PENDING\"")));

        mockMvc.perform(get("/api/services/cleaning/providers"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(profile.getId().toString())));
        mockMvc.perform(get("/api/services/repair/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").doesNotExist());
        mockMvc.perform(get("/api/admin/providers/category-requests")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(5)));

        mockMvc.perform(patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"APPROVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APPROVED")));

        mockMvc.perform(get("/api/services/repair/providers"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(profile.getId().toString())));
        org.junit.jupiter.api.Assertions.assertEquals(1, auditLogs.count());
        org.junit.jupiter.api.Assertions.assertEquals(1, outboxEvents.count());
    }

    @Test
    void rejectedCategoryCanBeRequestedAgainAndPendingRequestCanBeWithdrawn() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        String providerToken = "Bearer " + token(owner, "PROVIDER");
        String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

        mockMvc.perform(post("/api/provider/profile/categories")
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["repair"]}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"REJECT","reason":"Thiếu giấy tờ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")))
                .andExpect(jsonPath("$.rejectionReason", is("Thiếu giấy tờ")));

        mockMvc.perform(patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"REJECT"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/provider/profile/categories")
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["repair"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"id\":\"repair\",\"status\":\"PENDING\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Thiếu giấy tờ"))));

        mockMvc.perform(delete("/api/provider/profile/categories/repair")
                        .header("Authorization", providerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/provider/profile").header("Authorization", providerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories.length()", is(1)));
        mockMvc.perform(get("/api/admin/providers/category-requests")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void categoryRegistrationRejectsDuplicatesUnknownInactiveAndUnavailableCategories() throws Exception {
        UUID owner = UUID.randomUUID();
        when(identity.isActive(owner)).thenReturn(true);
        ProviderProfile profile = providers.save(new ProviderProfile(owner, "Provider",
                Set.of("cleaning"), "Hà Nội", "https://example.com/image.jpg", "Dịch vụ",
                ProviderStatus.APPROVED));
        String providerToken = "Bearer " + token(owner, "PROVIDER");
        String path = "/api/provider/profile/categories";

        mockMvc.perform(post(path)
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["repair","REPAIR"]}
                                """))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST))
                .when(catalogCategories).requireActiveCategory("missing");
        mockMvc.perform(post(path)
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["missing"]}
                                """))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.CONFLICT))
                .when(catalogCategories).requireActiveCategory("inactive");
        mockMvc.perform(post(path)
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["inactive"]}
                                """))
                .andExpect(status().isConflict());

        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE))
                .when(catalogCategories).requireActiveCategory("catalog-down");
        mockMvc.perform(post(path)
                        .header("Authorization", providerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryIds":["catalog-down"]}
                                """))
                .andExpect(status().isServiceUnavailable());

        org.junit.jupiter.api.Assertions.assertEquals(Set.of("cleaning"), profile.getCategoryIds());
    }

    private static String token(UUID id, String role) {
        return JwtTestKeys.token(id, role, "Provider");
    }
}
