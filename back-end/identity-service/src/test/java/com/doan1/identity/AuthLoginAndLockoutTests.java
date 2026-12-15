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
class AuthLoginAndLockoutTests extends IdentityServiceTestSupport {
    @Test
    void accountIsTemporarilyLockedAfterFiveFailedLoginAttempts() throws Exception {
        // Dùng số ngẫu nhiên chỉ có digits để tránh lỗi validate phone
        String suffix = String.valueOf(Math.abs(java.util.concurrent.ThreadLocalRandom.current().nextLong()) % 10000000L + 10000000L);
        String email = "lockout-" + suffix + "@example.com";
        String username = "lockout_" + suffix;
        String phone = "+84903" + suffix.substring(0, 7);
        String correctPassword = "CorrectPass123";

        accounts.save(new Account(email, phone, username, "Lockout User",
                new BCryptPasswordEncoder().encode(correctPassword), Role.CUSTOMER));

        // Đăng nhập sai 5 lần
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(("{\"identifier\":\"%s\",\"password\":\"WrongPassword\"}").formatted(email)))
                    .andExpect(status().isUnauthorized());
        }

        // Lần thứ 6 phải bị khóa (429) dù nhập đúng mật khẩu
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"identifier\":\"%s\",\"password\":\"%s\"}").formatted(email, correctPassword)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void adminCanListCustomerAndProviderAccountsWithoutSecretFields() throws Exception {
        String customerId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        accounts.save(new Account("list-customer-" + customerId + "@example.com", "+8491" + customerId.substring(0, 8),
                "list_customer_" + customerId, "Customer Example", "secret-hash", Role.CUSTOMER));
        String providerId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        accounts.save(new Account("list-provider-" + providerId + "@example.com", "+8492" + providerId.substring(0, 8),
                "list_provider_" + providerId, "Provider Example", "secret-hash", Role.PROVIDER));

        String response = mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("list-customer-" + customerId + "@example.com"));
        org.junit.jupiter.api.Assertions.assertTrue(response.contains("list-provider-" + providerId + "@example.com"));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanSuspendAccountWithAuditAndInternalStatusIsProtected() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"suspend@example.com","phoneNumber":"+84902223344",
                                 "username":"suspend_user","fullName":"Suspended","password":"StrongPass123",
                                 "role":"PROVIDER"}
                                """))
                .andExpect(status().isOk());
        var account = accounts.findByEmailIgnoreCase("suspend@example.com").orElseThrow();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/admin/users/" + account.getId() + "/status")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","reason":"Yêu cầu kiểm tra tài khoản"}
                                """))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(1, statusHistory.count());

        mockMvc.perform(get("/internal/accounts/" + account.getId() + "/status")
                        .header("X-Service-Api-Key", "profile-internal-key-for-identity-tests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SUSPENDED")));

        mockMvc.perform(get("/internal/accounts/" + account.getId() + "/status"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sharesOnlyAccountEmailWithNotificationServiceApiKey() throws Exception {
        Account account = accounts.save(new Account(
                "notification-recipient@example.com", "+84903334444",
                "notification_recipient", "Notification Recipient", "test-hash", Role.CUSTOMER));

        mockMvc.perform(get("/internal/accounts/" + account.getId() + "/email"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/accounts/" + account.getId() + "/email")
                        .header("X-Service-Api-Key", "profile-internal-key-for-identity-tests"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/accounts/" + account.getId() + "/email")
                        .header("X-Service-Api-Key", "notification-internal-key-for-identity-tests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("notification-recipient@example.com")))
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());
    }
}
