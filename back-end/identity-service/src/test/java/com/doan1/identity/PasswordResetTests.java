package com.doan1.identity;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.doan1.identity.entity.Account;
import com.doan1.identity.entity.PasswordResetToken;
import com.doan1.identity.enums.Role;
import com.doan1.identity.repository.PasswordResetTokenRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootTest(
    properties = {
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
  @Autowired private PasswordResetTokenRepository resetTokens;

  @Test
  void resetPasswordRejectsPasswordOver72BytesWithoutConsumingTheToken() throws Exception {
    String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    Account account =
        accounts.save(
            new Account(
                "bytes-" + identity + "@example.com",
                "+8490"
                    + java.util.concurrent.ThreadLocalRandom.current()
                        .nextInt(1_000_000, 9_999_999),
                "bytes_" + identity,
                "Bytes User",
                new BCryptPasswordEncoder().encode("OldPassword123"),
                Role.CUSTOMER,
                true,
                Instant.now()));
    String rawToken = UUID.randomUUID().toString().replace("-", "");
    resetTokens.save(
        new PasswordResetToken(
            account.getId(), sha256Hex(rawToken), Instant.now().plusSeconds(3600), Instant.now()));

    // 25 characters but 75 UTF-8 bytes (U+1EC7 takes 3 bytes): valid length, over BCrypt's limit.
    String tooManyBytes = "\\u1ec7".repeat(25);
    mockMvc
        .perform(
            post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\":\"%s\",\"newPassword\":\"%s\"}".formatted(rawToken, tooManyBytes)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail", containsString("72 byte")));

    // The rejected attempt must not burn the token: a valid password still works.
    mockMvc
        .perform(
            post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\":\"%s\",\"newPassword\":\"NewPassword123\"}".formatted(rawToken)))
        .andExpect(status().isOk());
  }

  private static String sha256Hex(String value) throws Exception {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void forgotPasswordAndResetPasswordFlow() throws Exception {
    String identity = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String email = "reset-" + identity + "@example.com";
    String oldPassword = "OldPassword123";
    String newPassword = "NewPassword123";

    accounts.save(
        new Account(
            email,
            "+8490" + identity.substring(0, 7),
            "reset_" + identity,
            "Reset User",
            new BCryptPasswordEncoder().encode(oldPassword),
            Role.CUSTOMER,
            true,
            Instant.now()));

    when(mailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));

    // Unknown and existing accounts receive the same generic response; the token is delivered by
    // email only.
    mockMvc
        .perform(
            post("/api/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"unknown@example.com\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.message", containsString("Nếu tài khoản tồn tại")))
        .andExpect(jsonPath("$.resetToken").doesNotExist());

    mockMvc
        .perform(
            post("/api/auth/forgot-password")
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
    mockMvc
        .perform(
            post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"token":"%s","newPassword":"%s"}
                    """
                        .formatted(resetToken, newPassword)))
        .andExpect(status().isOk());

    // 4. Token cannot be reused
    mockMvc
        .perform(
            post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"token":"%s","newPassword":"AnotherPassword123"}
                    """
                        .formatted(resetToken)))
        .andExpect(status().isBadRequest());

    // 5. Old password no longer works
    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + email + "\",\"password\":\"" + oldPassword + "\"}"))
        .andExpect(status().isUnauthorized());

    // 6. New password works
    mockMvc
        .perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + email + "\",\"password\":\"" + newPassword + "\"}"))
        .andExpect(status().isOk());
  }
}
