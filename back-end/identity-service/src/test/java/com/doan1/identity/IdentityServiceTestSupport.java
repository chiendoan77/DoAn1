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
abstract class IdentityServiceTestSupport {
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        JwtTestKeys.registerKeyPair(registry);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected AccountRepository accounts;

    @Autowired
    protected AccountStatusHistoryRepository statusHistory;

    @MockBean
    protected JavaMailSender mailSender;

    @BeforeEach
    void configureMailSender() {
        when(mailSender.createMimeMessage())
                .thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }
















    protected void registerCustomer(String email, String phone, String username) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","phoneNumber":"%s","username":"%s",
                                 "fullName":"Email Verification","password":"StrongPass123","role":"CUSTOMER"}
                                """.formatted(email, phone, username)))
                .andExpect(status().isOk());
    }

    protected String captureVerificationCode() throws Exception {
        ArgumentCaptor<MimeMessage> emailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        String emailBody = emailCaptor.getValue().getContent().toString();
        java.util.regex.Matcher codeMatch = java.util.regex.Pattern
                .compile("Mã xác thực email của bạn là: ([0-9]{8})")
                .matcher(emailBody);
        org.junit.jupiter.api.Assertions.assertTrue(codeMatch.find());
        return codeMatch.group(1);
    }

    protected static String token(UUID id, String role) {
        return JwtTestKeys.token(id, role, "Admin");
    }
}
