package com.doan1.profile;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.profile.entity.ProviderProfile;
import com.doan1.profile.enums.ProviderStatus;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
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
      "services.catalog.api-key=profile-catalog-internal-key-for-profile-tests",
      "service.api-keys.review=review-internal-key-for-profile-tests"
    })
@AutoConfigureMockMvc
class ProviderApplicationTests extends ProfileServiceTestSupport {
  @Test
  void providerCanApplyAndReadOwnProfileWithContactDetails() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
    String providerToken = "Bearer " + token(owner, "PROVIDER");

    mockMvc
        .perform(
            post("/api/provider/applications")
                .header("Authorization", providerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"fullName":"Nguyễn An","phoneNumber":"0901234567",
                                 "categoryIds":["cleaning"],"address":"Hà Nội",
                                 "imageUrl":"https://example.com/image.jpg","description":"Dịch vụ"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fullName", is("Nguyễn An")))
        .andExpect(jsonPath("$.phoneNumber", is("0901234567")))
        .andExpect(jsonPath("$.status", is("PENDING")));

    mockMvc
        .perform(get("/api/provider/profile").header("Authorization", providerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phoneNumber", is("0901234567")));
  }

  @Test
  void providerCannotApplyWhenIdentityAccountIsSuspended() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(identity.isActive(accountId)).thenReturn(false);
    mockMvc
        .perform(
            post("/api/provider/applications")
                .header("Authorization", "Bearer " + token(accountId, "PROVIDER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"fullName":"Nguyễn An","phoneNumber":"0901234567",
                                 "categoryIds":["cleaning"],"address":"Hà Nội",
                                 "imageUrl":"https://example.com/image.jpg","description":"Dịch vụ"}
                                """))
        .andExpect(status().isForbidden());
  }

  @Test
  void providerPhoneIsNotReturnedByPublicProfileEndpoint() throws Exception {
    UUID owner = UUID.randomUUID();
    when(identity.isActive(owner)).thenReturn(true);
    ProviderProfile profile =
        providers.save(
            new ProviderProfile(
                owner,
                "Nguyễn An",
                "0901234567",
                Set.of("repair"),
                "Hà Nội",
                "https://example.com/image.jpg",
                "Dịch vụ",
                ProviderStatus.APPROVED));
    String providerToken = "Bearer " + token(owner, "PROVIDER");

    mockMvc
        .perform(get("/api/provider/profile").header("Authorization", providerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phoneNumber", is("0901234567")));

    mockMvc
        .perform(get("/api/services/repair/providers/" + profile.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phoneNumber").doesNotExist());
  }
}
