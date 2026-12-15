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
class EmailVerificationTests extends IdentityServiceTestSupport {
    @Test
    void rejectsExpiredEmailVerificationCode() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "expired-" + suffix + "@example.com";
        registerCustomer(email, "+8490" + java.util.concurrent.ThreadLocalRandom.current()
                .nextInt(100_000_000, 1_000_000_000), "expired_" + suffix);
        String code = captureVerificationCode();
        Account account = accounts.findByEmailIgnoreCase(email).orElseThrow();
        account.issueEmailVerificationCode(new BCryptPasswordEncoder().encode(code),
                java.time.Instant.now().minusSeconds(1), java.time.Instant.now().minusSeconds(2));
        accounts.save(account);

        mockMvc.perform(post("/api/auth/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isBadRequest());
        org.junit.jupiter.api.Assertions.assertFalse(account.isEmailVerified());
    }

    @Test
    void invalidVerificationCodeIsLimitedToFiveAttempts() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "attempts-" + identity + "@example.com";
        registerCustomer(email, "+8490" + java.util.concurrent.ThreadLocalRandom.current()
                .nextInt(100_000_000, 1_000_000_000), "attempts_" + identity);
        String validCode = captureVerificationCode();
        String invalidCode = validCode.equals("00000000") ? "00000001" : "00000000";

        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/email-verification/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"code\":\"" + invalidCode + "\"}"))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/auth/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"code\":\"" + validCode + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resendDoesNotSendAnotherVerificationCodeWithinCooldown() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "resend-" + identity + "@example.com";
        registerCustomer(email, "+8490" + java.util.concurrent.ThreadLocalRandom.current()
                .nextInt(100_000_000, 1_000_000_000), "resend_" + identity);
        captureVerificationCode();

        mockMvc.perform(post("/api/auth/email-verification/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu tài khoản cần xác thực")));

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }
}
