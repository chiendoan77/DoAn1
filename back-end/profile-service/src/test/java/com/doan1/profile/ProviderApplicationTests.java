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
class ProviderApplicationTests extends ProfileServiceTestSupport {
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
}
