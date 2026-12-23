package com.doan1.profile;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.api.PageResponse;
import com.doan1.profile.client.ReviewVisibilityClient;
import com.doan1.profile.client.ReviewVisibilityClient.ReviewVisibilityItem;
import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import com.doan1.profile.service.ProviderProfileService;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;

class ProviderSuspensionTests extends ProfileServiceTestSupport {
  @Autowired private ProviderProfileService providerProfiles;
  @MockBean private ReviewVisibilityClient reviews;

  private ProviderProfile approvedProfile(UUID owner) {
    return providers.save(
        new ProviderProfile(
            owner,
            "Provider",
            Set.of("cleaning"),
            "Hà Nội",
            "https://example.com/image.jpg",
            "Dịch vụ",
            ProviderStatus.APPROVED,
            java.time.Instant.now()));
  }

  private ProviderProfile suspendedProfile(UUID owner) {
    ProviderProfile profile = approvedProfile(owner);
    profile.setSuspended(true);
    return providers.save(profile);
  }

  @Test
  void suspendedProviderCannotEditProfileOrRequestCategories() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
    suspendedProfile(owner);
    String providerToken = "Bearer " + token(owner, "PROVIDER");

    mockMvc
        .perform(
            put("/api/provider/profile")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"fullName":"Tên mới","phoneNumber":"0987654321",
                                 "categoryIds":["repair"],"address":"Hà Nội mới",
                                 "imageUrl":"https://example.com/new.jpg","description":"Mô tả mới"}
                                """))
        .andExpect(status().isForbidden());

    mockMvc
        .perform(
            post("/api/provider/profile/categories")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryIds\":[\"repair\"]}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void suspendingProviderPublishesSuspensionEventForCatalog() throws Exception {
    ProviderProfile profile = approvedProfile(UUID.randomUUID());
    String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/suspension")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"suspended\":true}"))
        .andExpect(status().isOk());

    org.junit.jupiter.api.Assertions.assertEquals(1, outboxEvents.count());
    var event = outboxEvents.findAll().get(0);
    org.junit.jupiter.api.Assertions.assertEquals("ProviderSuspended", event.getEventType());
    org.junit.jupiter.api.Assertions.assertEquals(
        "profile.provider.suspension", event.getRoutingKey());
    org.junit.jupiter.api.Assertions.assertTrue(
        event.getPayload().contains(profile.getId().toString()));
  }

  @Test
  void reconciliationReappliesHiddenReviewsAndRepublishesSuspensions() throws Exception {
    ProviderProfile profile = approvedProfile(UUID.randomUUID());
    UUID hiddenReview = UUID.randomUUID();
    UUID visibleReview = UUID.randomUUID();
    providerProfiles.addRatingReview(hiddenReview, profile.getId(), 5);
    providerProfiles.addRatingReview(visibleReview, profile.getId(), 3);
    suspendedProfile(UUID.randomUUID());

    when(reviews.providerVisibility(0, 200))
        .thenReturn(
            new PageResponse<>(
                List.of(
                    new ReviewVisibilityItem(hiddenReview, profile.getId(), 5, true),
                    new ReviewVisibilityItem(visibleReview, profile.getId(), 3, false)),
                2,
                1,
                200,
                0));

    mockMvc
        .perform(
            post("/api/admin/providers/reconciliation")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratingsProcessed", is(2)))
        .andExpect(jsonPath("$.ratingsSkippedMissingProvider", is(0)))
        .andExpect(jsonPath("$.suspensionsRepublished", is(1)));

    ProviderProfile updated = providers.findById(profile.getId()).orElseThrow();
    org.junit.jupiter.api.Assertions.assertEquals(1, updated.getReviewCount());
    org.junit.jupiter.api.Assertions.assertEquals(3.0, updated.getRating());
  }
}
