package com.doan1.profile;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;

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
class ProviderCategoryTests extends ProfileServiceTestSupport {
  @Test
  void approvedProviderCanRequestFiveCategoriesAndTheyRemainPendingUntilAdminApproval()
      throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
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
    String providerToken = "Bearer " + token(owner, "PROVIDER");
    String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

    mockMvc
        .perform(
            post("/api/provider/profile/categories")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["repair","plumbing","hvac","electrical","painting"]}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("APPROVED")))
        .andExpect(jsonPath("$.categories.length()", is(6)))
        .andExpect(content().string(containsString("\"id\":\"repair\",\"status\":\"PENDING\"")));

    mockMvc
        .perform(get("/api/services/cleaning/providers"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(profile.getId().toString())));
    mockMvc
        .perform(get("/api/services/repair/providers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0]").doesNotExist());
    mockMvc
        .perform(get("/api/admin/providers/category-requests").header("Authorization", adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements", is(5)));

    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"decision":"APPROVE"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("APPROVED")));

    mockMvc
        .perform(get("/api/services/repair/providers"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(profile.getId().toString())));
    org.junit.jupiter.api.Assertions.assertEquals(1, auditLogs.count());
    var changes = outboxEvents.findAll();
    org.junit.jupiter.api.Assertions.assertEquals(
        5,
        changes.stream()
            .filter(event -> event.getEventType().equals("ProviderCategoryRequested"))
            .count());
    org.junit.jupiter.api.Assertions.assertEquals(
        1,
        changes.stream()
            .filter(event -> event.getEventType().equals("ProviderCategoryApproved"))
            .count());
    mockMvc
        .perform(get("/api/admin/providers/pending-counts").header("Authorization", adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.providers", is(0)))
        .andExpect(jsonPath("$.categories", is(4)));
    mockMvc
        .perform(get("/api/admin/providers/pending-counts").header("Authorization", providerToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void categoryRegistrationRejectsDuplicatesUnknownInactiveAndUnavailableCategories()
      throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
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
    String providerToken = "Bearer " + token(owner, "PROVIDER");
    String path = "/api/provider/profile/categories";

    mockMvc
        .perform(
            post(path)
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["repair","REPAIR"]}
                                """))
        .andExpect(status().isBadRequest());

    org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST))
        .when(catalogCategories)
        .requireActiveCategory("missing");
    mockMvc
        .perform(
            post(path)
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["missing"]}
                                """))
        .andExpect(status().isBadRequest());

    org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.CONFLICT))
        .when(catalogCategories)
        .requireActiveCategory("inactive");
    mockMvc
        .perform(
            post(path)
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["inactive"]}
                                """))
        .andExpect(status().isConflict());

    org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE))
        .when(catalogCategories)
        .requireActiveCategory("catalog-down");
    mockMvc
        .perform(
            post(path)
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["catalog-down"]}
                                """))
        .andExpect(status().isServiceUnavailable());

    org.junit.jupiter.api.Assertions.assertEquals(Set.of("cleaning"), profile.getCategoryIds());
  }

  @Test
  void rejectedCategoryCanBeRequestedAgainAndPendingRequestCanBeWithdrawn() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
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
    String providerToken = "Bearer " + token(owner, "PROVIDER");
    String adminToken = "Bearer " + token(UUID.randomUUID(), "ADMIN");

    mockMvc
        .perform(
            post("/api/provider/profile/categories")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["repair"]}
                                """))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"decision":"REJECT","reason":"Thiếu giấy tờ"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("REJECTED")))
        .andExpect(jsonPath("$.rejectionReason", is("Thiếu giấy tờ")));

    mockMvc
        .perform(
            patch("/api/admin/providers/" + profile.getId() + "/categories/repair/approval")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"decision":"REJECT"}
                                """))
        .andExpect(status().isBadRequest());

    mockMvc
        .perform(
            post("/api/provider/profile/categories")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"categoryIds":["repair"]}
                                """))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("\"id\":\"repair\",\"status\":\"PENDING\"")))
        .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Thiếu giấy tờ"))));

    mockMvc
        .perform(
            delete("/api/provider/profile/categories/repair")
                .header("Authorization", providerToken))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/admin/providers/pending-counts").header("Authorization", adminToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categories", is(0)));
    org.junit.jupiter.api.Assertions.assertTrue(
        outboxEvents.findAll().stream()
            .anyMatch(event -> "ProviderCategoryWithdrawn".equals(event.getEventType())));
    mockMvc
        .perform(get("/api/provider/profile").header("Authorization", providerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categories.length()", is(1)));
    mockMvc
        .perform(
            get("/api/admin/providers/category-requests")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER")))
        .andExpect(status().isForbidden());
  }
}
