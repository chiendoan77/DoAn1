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
class ProviderAdministrationTests extends ProfileServiceTestSupport {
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
}
