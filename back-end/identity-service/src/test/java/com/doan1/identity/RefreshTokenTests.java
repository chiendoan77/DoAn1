package com.doan1.identity;

import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.repository.AccountStatusHistoryRepository;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.Role;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;
import java.util.Base64;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.javamail.JavaMailSender;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.any;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:identity;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "identity.password-reset-email.enabled=true",
        "management.health.mail.enabled=false",
        "service.api-keys.profile=profile-internal-key-for-identity-tests",
        "service.api-keys.notification=notification-internal-key-for-identity-tests"
})
@AutoConfigureMockMvc
class RefreshTokenTests extends IdentityServiceTestSupport {
    @Test
    void logoutRevokesAdminSessionsWithoutDeletingAdminAccount() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "admin-" + identity + "@example.com";
        String password = "StrongPass123";
        accounts.save(new Account(email, "+8490" + identity.substring(0, 7), "admin_" + identity,
                "Admin", new BCryptPasswordEncoder().encode(password), Role.ADMIN));
        String otherAdminIdentity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Account otherAdmin = accounts.save(new Account("other-admin-" + otherAdminIdentity + "@example.com",
                "+8490" + otherAdminIdentity.substring(0, 7), "admin_" + otherAdminIdentity,
                "Other Admin", "unused-hash", Role.ADMIN));

        String firstLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String firstRefresh = firstLogin.replaceAll("(?s).*\"refreshToken\":\"([^\"]+)\".*", "$1");
        String secondLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secondRefresh = secondLogin.replaceAll("(?s).*\"refreshToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + firstRefresh + "\"}"))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(accounts.findByEmailIgnoreCase(email).isPresent());
        org.junit.jupiter.api.Assertions.assertTrue(accounts.findById(otherAdmin.getId()).isPresent());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesCustomerSessionWithoutDeletingTheAccount() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "customer-" + identity + "@example.com";
        String password = "StrongPass123";
        Account customer = accounts.save(new Account(email, "+8490" + identity.substring(0, 7),
                "customer_" + identity, "Customer", new BCryptPasswordEncoder().encode(password), Role.CUSTOMER));
        String login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String refreshToken = login.replaceAll("(?s).*\"refreshToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(accounts.findById(customer.getId()).isPresent());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutWithUnknownRefreshTokenDoesNotDeleteAdmin() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "admin-" + identity + "@example.com";
        Account admin = accounts.save(new Account(email, "+8490" + identity.substring(0, 7),
                "admin_" + identity, "Admin", "unused-hash", Role.ADMIN));
        String unknownToken = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + unknownToken + "\"}"))
                .andExpect(status().isOk());

        org.junit.jupiter.api.Assertions.assertTrue(accounts.findById(admin.getId()).isPresent());
    }

    @Test
    void rotatesRefreshTokensAndRevokesTheEntireFamilyWhenAnOldTokenIsReused() throws Exception {
        accounts.save(new Account("rotation@example.com", "+84902223355", "rotation_user", "Rotation",
                new BCryptPasswordEncoder().encode("StrongPass123"), Role.CUSTOMER));

        String login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"rotation@example.com","password":"StrongPass123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String originalRefresh = login.replaceAll("(?s).*\"refreshToken\":\"([^\"]+)\".*", "$1");

        String rotation = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + originalRefresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String rotatedRefresh = rotation.replaceAll("(?s).*\"refreshToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + originalRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + rotatedRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }
}
