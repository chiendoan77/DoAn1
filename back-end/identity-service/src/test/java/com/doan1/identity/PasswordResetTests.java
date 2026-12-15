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
class PasswordResetTests extends IdentityServiceTestSupport {
    @Test
    void forgotPasswordAndResetPasswordFlow() throws Exception {
        String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String email = "reset-" + identity + "@example.com";
        String oldPassword = "OldPassword123";
        String newPassword = "NewPassword123";

        accounts.save(new Account(email, "+8490" + identity.substring(0, 7),
                "reset_" + identity, "Reset User", new BCryptPasswordEncoder().encode(oldPassword), Role.CUSTOMER));

        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        // Unknown and existing accounts receive the same generic response; the token is delivered by email only.
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"unknown@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("Nếu tài khoản tồn tại")))
                .andExpect(jsonPath("$.resetToken").doesNotExist());

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").doesNotExist());
        ArgumentCaptor<MimeMessage> emailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        String emailBody = emailCaptor.getValue().getContent().toString();
        String resetToken = emailBody.replaceAll("(?s).*reset-password\\?token=([0-9a-f]{32}).*", "$1");
        org.junit.jupiter.api.Assertions.assertEquals(32, resetToken.length());

        // 3. Reset password with valid token
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"%s"}
                                """.formatted(resetToken, newPassword)))
                .andExpect(status().isOk());

        // 4. Token cannot be reused
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s","newPassword":"AnotherPassword123"}
                                """.formatted(resetToken)))
                .andExpect(status().isBadRequest());

        // 5. Old password no longer works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"" + oldPassword + "\"}"))
                .andExpect(status().isUnauthorized());

        // 6. New password works
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + email + "\",\"password\":\"" + newPassword + "\"}"))
                .andExpect(status().isOk());
    }
}
