package com.doan1.profile;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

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
class ProviderDiscoveryTests extends ProfileServiceTestSupport {
  @Test
  void adminCanListAllProvidersWithSuspensionStateAndPagination() throws Exception {
    ProviderProfile active =
        providers.save(
            new ProviderProfile(
                UUID.randomUUID(),
                "Provider Active",
                Set.of("cleaning"),
                "Hà Nội",
                "https://example.com/active.jpg",
                "Mô tả",
                ProviderStatus.APPROVED,
                java.time.Instant.now()));
    ProviderProfile suspended =
        new ProviderProfile(
            UUID.randomUUID(),
            "Provider Suspended",
            Set.of("repair"),
            "Hồ Chí Minh",
            "https://example.com/suspended.jpg",
            "Mô tả",
            ProviderStatus.APPROVED,
            java.time.Instant.now());
    suspended.setSuspended(true);
    providers.save(suspended);

    mockMvc
        .perform(
            get("/api/admin/providers?page=0&size=20")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(2)))
        .andExpect(jsonPath("$.totalElements", is(2)))
        .andExpect(jsonPath("$.totalPages", is(1)))
        .andExpect(content().string(containsString(active.getId().toString())))
        .andExpect(content().string(containsString(suspended.getId().toString())))
        .andExpect(content().string(containsString("\"suspended\":true")));

    mockMvc
        .perform(
            get("/api/admin/providers?page=0&size=20")
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER")))
        .andExpect(status().isForbidden());
  }

  @Test
  void catalogEligibilityIsCheckedForTheRequestedApprovedCategory() throws Exception {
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
    profile.requestCategory("repair", java.time.Instant.now());
    providers.save(profile);
    when(identity.isActive(owner)).thenReturn(true);
    String path = "/internal/profiles/providers/" + owner + "/eligibility";
    String apiKey = "catalog-internal-key-for-profile-tests";

    mockMvc
        .perform(get(path).header("X-Service-Api-Key", apiKey).param("categoryId", "cleaning"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eligible", is(true)));
    mockMvc
        .perform(get(path).header("X-Service-Api-Key", apiKey).param("categoryId", "repair"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eligible", is(false)));
  }

  @Test
  void catalogEligibilityRequiresActiveAccountAndApprovedProfile() throws Exception {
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
    when(identity.isActive(owner)).thenReturn(true);
    mockMvc
        .perform(
            get("/internal/profiles/providers/" + owner + "/eligibility")
                .param("categoryId", "cleaning")
                .header("X-Service-Api-Key", "catalog-internal-key-for-profile-tests"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eligible", is(true)))
        .andExpect(jsonPath("$.providerId", is(profile.getId().toString())));
  }

  @Test
  void publicProviderLookupHidesUnapprovedAndSuspendedProfiles() throws Exception {
    UUID owner = UUID.randomUUID();
    ProviderProfile pending =
        providers.save(
            new ProviderProfile(
                owner,
                "Provider",
                Set.of("cleaning"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Dịch vụ",
                ProviderStatus.PENDING,
                java.time.Instant.now()));
    mockMvc
        .perform(get("/api/services/cleaning/providers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0]").doesNotExist());

    pending.setStatus(ProviderStatus.APPROVED);
    pending.setSuspended(true);
    providers.save(pending);
    mockMvc
        .perform(get("/api/services/cleaning/providers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0]").doesNotExist());
  }

  @Test
  void publicProviderPageAllowsTwelveAndCapsLargerRequestsAtTwelve() throws Exception {
    for (int index = 0; index < 25; index++) {
      providers.save(
          new ProviderProfile(
              UUID.randomUUID(),
              "Provider %02d".formatted(index),
              Set.of("cleaning"),
              "Hà Nội",
              "https://example.com/image.jpg",
              "Dịch vụ",
              ProviderStatus.APPROVED,
              java.time.Instant.now()));
    }

    mockMvc
        .perform(
            get("/api/services/cleaning/providers/page").param("page", "0").param("limit", "12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(12)))
        .andExpect(jsonPath("$.size", is(12)))
        .andExpect(jsonPath("$.totalElements", is(25)))
        .andExpect(jsonPath("$.totalPages", is(3)));

    mockMvc
        .perform(
            get("/api/services/cleaning/providers/page").param("page", "0").param("limit", "99"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(12)))
        .andExpect(jsonPath("$.size", is(12)));
  }

  @Test
  void publicProviderPagesIncludeApprovedProfilesBeyondTheFirstTen() throws Exception {
    for (int index = 0; index < 11; index++) {
      providers.save(
          new ProviderProfile(
              UUID.randomUUID(),
              "Provider %02d".formatted(index),
              Set.of("repair"),
              "Hà Nội",
              "https://example.com/image.jpg",
              "Dịch vụ",
              ProviderStatus.APPROVED,
              java.time.Instant.now()));
    }

    mockMvc
        .perform(get("/api/services/repair/providers/page").param("page", "0"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(10)))
        .andExpect(jsonPath("$.totalElements", is(11)))
        .andExpect(jsonPath("$.totalPages", is(2)))
        .andExpect(jsonPath("$.number", is(0)));

    mockMvc
        .perform(get("/api/services/repair/providers/page").param("page", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(1)))
        .andExpect(jsonPath("$.content[0].fullName", is("Provider 10")))
        .andExpect(jsonPath("$.number", is(1)));
  }

  @Test
  void searchProvidersAppliesSortBeforePagination() throws Exception {
    ProviderProfile higherRated =
        new ProviderProfile(
            UUID.randomUUID(),
            "Điện lạnh Bách Khoa",
            Set.of("repair"),
            "Hà Nội",
            "https://example.com/a.jpg",
            "Sửa chữa",
            ProviderStatus.APPROVED,
            java.time.Instant.now());
    higherRated.setRatingAndReviewCount(5.0, 10);
    ProviderProfile moreReviewed =
        new ProviderProfile(
            UUID.randomUUID(),
            "An Phát",
            Set.of("repair"),
            "Hà Nội",
            "https://example.com/b.jpg",
            "Sửa chữa",
            ProviderStatus.APPROVED,
            java.time.Instant.now());
    moreReviewed.setRatingAndReviewCount(4.8, 20);
    providers.saveAll(List.of(higherRated, moreReviewed));

    mockMvc
        .perform(
            get("/api/services/providers/search")
                .param("categoryId", "repair")
                .param("sort", "reviews"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].fullName", is("An Phát")));

    mockMvc
        .perform(
            get("/api/services/providers/search")
                .param("categoryId", "repair")
                .param("sort", "rating"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].fullName", is("Điện lạnh Bách Khoa")));
  }

  @Test
  void searchProvidersSupportsKeywordAndMinRating() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
    ProviderProfile p1 =
        new ProviderProfile(
            owner,
            "Điện Lạnh Bách Khoa",
            Set.of("repair"),
            "Hà Nội",
            "https://example.com/p1.jpg",
            "Chuyên sửa máy giặt điều hòa",
            ProviderStatus.APPROVED,
            java.time.Instant.now());
    p1.setRatingAndReviewCount(5.0, 10);
    providers.save(p1);

    mockMvc
        .perform(
            get("/api/services/providers/search").param("q", "Bách Khoa").param("minRating", "4.0"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(1)))
        .andExpect(jsonPath("$.content[0].fullName", is("Điện Lạnh Bách Khoa")));

    mockMvc
        .perform(get("/api/services/providers/search").param("q", "Không tồn tại"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()", is(0)));
  }
}
