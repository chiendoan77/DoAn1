package com.doan1.profile;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.service.ProviderRatingService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

@SpringBootTest(
    properties = {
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
      "services.catalog.api-key=profile-catalog-internal-key-for-profile-tests"
    })
@AutoConfigureMockMvc
class ProviderAdministrationTests extends ProfileServiceTestSupport {
  @Autowired private ProviderRatingService ratings;

  @Test
  void adminCanCreateProviderProfileDirectly() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(identity.fetchStatus(accountId))
        .thenReturn(
            new com.doan1.profile.client.IdentityAccountClient.AccountStatusResponse(
                "ACTIVE", "PROVIDER"));

    UUID adminId = UUID.randomUUID();
    String adminToken = "Bearer " + token(adminId, "ADMIN");

    mockMvc
        .perform(
            post("/api/admin/providers")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {
                                  "identityAccountId": "%s",
                                  "fullName": "Thợ Do Admin Tạo",
                                  "categoryIds": ["cleaning"],
                                  "address": "TP. Hồ Chí Minh",
                                  "imageUrl": "https://example.com/admin-created.jpg",
                                  "description": "Hồ sơ do Admin tạo hộ"
                                }
                                """
                        .formatted(accountId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("APPROVED")))
        .andExpect(jsonPath("$.fullName", is("Thợ Do Admin Tạo")));
  }

  @Test
  void adminCanRejectProviderWithReasonAndUpdatingProfileClearsReason() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Thợ Điện Lạnh",
                "0901234567",
                Set.of("repair"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Sửa chữa",
                ProviderStatus.PENDING,
                java.time.Instant.now()));

    UUID adminId = UUID.randomUUID();
    String adminToken = "Bearer " + token(adminId, "ADMIN");
    String providerToken = "Bearer " + token(owner, "PROVIDER");

    // Admin rejects with reason
    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/approval")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"approved":false,"reason":"Thiếu chứng chỉ hành nghề"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("REJECTED")))
        .andExpect(jsonPath("$.rejectionReason", is("Thiếu chứng chỉ hành nghề")));

    // Provider views own profile and sees reason
    mockMvc
        .perform(get("/api/provider/profile").header("Authorization", providerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("REJECTED")))
        .andExpect(jsonPath("$.rejectionReason", is("Thiếu chứng chỉ hành nghề")));

    // Provider updates profile -> becomes PENDING and rejectionReason cleared
    mockMvc
        .perform(
            put("/api/provider/profile")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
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
    mockMvc
        .perform(get("/api/admin/providers/pending-counts").header("Authorization", adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.providers", is(1)))
        .andExpect(jsonPath("$.categories", is(0)));
    org.junit.jupiter.api.Assertions.assertTrue(
        outboxEvents.findAll().stream()
            .anyMatch(event -> "ProviderSubmitted".equals(event.getEventType())));
  }

  @Test
  void approvingProviderPersistsDecisionEventToOutbox() throws Exception {
    UUID owner = UUID.randomUUID();
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Nhà cung cấp",
                "0901234567",
                Set.of("repair"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Sửa chữa",
                ProviderStatus.PENDING,
                java.time.Instant.now()));
    String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/approval")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("APPROVED")));

    org.junit.jupiter.api.Assertions.assertEquals(1, outboxEvents.count());
    var event = outboxEvents.findAll().get(0);
    org.junit.jupiter.api.Assertions.assertEquals("ProviderApproved", event.getEventType());
    org.junit.jupiter.api.Assertions.assertEquals(
        "profile.provider.approved", event.getRoutingKey());
    org.junit.jupiter.api.Assertions.assertTrue(event.getPayload().contains(owner.toString()));
  }

  @Test
  void reviewRatingUpdateIsIdempotent() throws Exception {
    UUID owner = UUID.randomUUID();
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Provider",
                Set.of("cleaning"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Dịch vụ",
                ProviderStatus.APPROVED,
                java.time.Instant.now()));
    UUID reviewId = UUID.randomUUID();
    for (int attempt = 0; attempt < 2; attempt++) {
      ratings.applyRating(reviewId, profile.getId(), 5, false, java.time.Instant.now());
    }
    ProviderProfile updated = providers.findById(profile.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(1, updated.getReviewCount());
    org.junit.jupiter.api.Assertions.assertEquals(5.0, updated.getRating());
  }

  @Test
  void editedReviewReplacesItsContributionInAverage() throws Exception {
    UUID owner = UUID.randomUUID();
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Provider",
                Set.of("cleaning"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Dịch vụ",
                ProviderStatus.APPROVED,
                java.time.Instant.now()));
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    ratings.applyRating(first, profile.getId(), 5, false, java.time.Instant.now());
    ratings.applyRating(second, profile.getId(), 3, false, java.time.Instant.now());
    ratings.applyRating(first, profile.getId(), 1, false, java.time.Instant.now());
    ProviderProfile updated = providers.findById(profile.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(2, updated.getReviewCount());
    org.junit.jupiter.api.Assertions.assertEquals(2.0, updated.getRating());
  }

  @Test
  void hiddenReviewStopsCountingAndUnhidingRestoresIt() throws Exception {
    UUID owner = UUID.randomUUID();
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Provider",
                Set.of("cleaning"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Dịch vụ",
                ProviderStatus.APPROVED,
                java.time.Instant.now()));
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    ratings.applyRating(first, profile.getId(), 5, false, java.time.Instant.now());
    ratings.applyRating(second, profile.getId(), 3, false, java.time.Instant.now());
    ratings.applyRating(first, profile.getId(), 5, true, java.time.Instant.now());
    ProviderProfile hidden = providers.findById(profile.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(1, hidden.getReviewCount());
    org.junit.jupiter.api.Assertions.assertEquals(3.0, hidden.getRating());
    ratings.applyRating(first, profile.getId(), 5, false, java.time.Instant.now());
    ProviderProfile restored = providers.findById(profile.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(2, restored.getReviewCount());
    org.junit.jupiter.api.Assertions.assertEquals(4.0, restored.getRating());
  }
}
