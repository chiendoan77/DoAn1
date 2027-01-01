package com.doan1.profile;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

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
class CustomerProfileTests extends ProfileServiceTestSupport {
  @Test
  void adminCanUploadImageOnlyForActiveAccountWithoutProviderProfile() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(identity.fetchStatus(accountId))
        .thenReturn(
            new com.doan1.profile.client.IdentityAccountClient.AccountStatusResponse(
                "ACTIVE", "PROVIDER"));
    when(imageStorage.uploadProviderImage(eq(accountId), any()))
        .thenReturn("https://images.example.com/providers/profile");

    mockMvc
        .perform(
            multipart("/api/admin/providers/" + accountId + "/image")
                .file(new MockMultipartFile("file", "provider.png", "image/png", new byte[] {1}))
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.imageUrl", is("https://images.example.com/providers/profile")));

    verify(identity).fetchStatus(accountId);
    verify(imageStorage).uploadProviderImage(eq(accountId), any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"http://example.com/x", "bad", "https://bad host/a", "https:///wrong"})
  void rejectsMalformedAvatarBeforeSavingProfile(String avatar) throws Exception {
    String authorization = "Bearer " + token(UUID.randomUUID(), "CUSTOMER");
    mockMvc
        .perform(
            put("/api/customer/profile")
                .header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"displayName":"Test","phoneNumber":"0901234567",
                     "defaultAddress":"Ha Noi","avatarUrl":"%s"}
                    """
                        .formatted(avatar)))
        .andExpect(status().isBadRequest());
    mockMvc
        .perform(get("/api/customer/profile").header("Authorization", authorization))
        .andExpect(status().isNotFound());
  }

  @Test
  void customerCanCreateAndReadOwnProfile() throws Exception {
    UUID customerId = UUID.randomUUID();
    String authorization = "Bearer " + token(customerId, "CUSTOMER");

    mockMvc
        .perform(get("/api/customer/profile").header("Authorization", authorization))
        .andExpect(status().isNotFound());

    mockMvc
        .perform(
            put("/api/customer/profile")
                .header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                                {"displayName":"Khách hàng","phoneNumber":"0901234567",
                                 "defaultAddress":"Quận 1, TP. Hồ Chí Minh",
                                 "avatarUrl":"https://example.com/avatar.jpg"}
                                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName", is("Khách hàng")))
        .andExpect(jsonPath("$.defaultAddress", is("Quận 1, TP. Hồ Chí Minh")))
        .andExpect(jsonPath("$.avatarUrl", is("https://example.com/avatar.jpg")));

    mockMvc
        .perform(get("/api/customer/profile").header("Authorization", authorization))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.phoneNumber", is("0901234567")))
        .andExpect(jsonPath("$.avatarUrl", is("https://example.com/avatar.jpg")));
  }

  @Test
  void customerCanUploadOwnAvatar() throws Exception {
    UUID customerId = UUID.randomUUID();
    MockMultipartFile image =
        new MockMultipartFile(
            "file",
            "avatar.png",
            "image/png",
            new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
    String imageUrl = "https://images.example.com/customers/avatar";
    when(imageStorage.uploadCustomerAvatar(eq(customerId), any())).thenReturn(imageUrl);

    mockMvc
        .perform(
            multipart("/api/customer/profile/avatar")
                .file(image)
                .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.imageUrl", is(imageUrl)));

    verify(imageStorage).uploadCustomerAvatar(eq(customerId), any());
  }

  @Test
  void inactiveProviderCannotUploadProfileImage() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(identity.isActive(accountId)).thenReturn(false);

    mockMvc
        .perform(
            multipart("/api/provider/profile/image")
                .file(new MockMultipartFile("file", "provider.png", "image/png", new byte[] {1}))
                .header("Authorization", "Bearer " + token(accountId, "PROVIDER")))
        .andExpect(status().isForbidden());

    verifyNoInteractions(imageStorage);
  }

  @Test
  void providerCannotUploadCustomerAvatar() throws Exception {
    mockMvc
        .perform(
            multipart("/api/customer/profile/avatar")
                .file(new MockMultipartFile("file", "avatar.png", "image/png", new byte[] {1}))
                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "PROVIDER")))
        .andExpect(status().isForbidden());

    verifyNoInteractions(imageStorage);
  }
}
