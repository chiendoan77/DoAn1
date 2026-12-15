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
class CustomerProfileTests extends ProfileServiceTestSupport {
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
    void providerCannotUploadCustomerAvatar() throws Exception {
        mockMvc.perform(multipart("/api/customer/profile/avatar")
                                .file(new MockMultipartFile("file", "avatar.png", "image/png", new byte[] {1}))
                                .header("Authorization", "Bearer " + token(UUID.randomUUID(), "PROVIDER")))
                        .andExpect(status().isForbidden());

        verifyNoInteractions(imageStorage);
    }
}
