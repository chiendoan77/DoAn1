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
class IdentityServiceApplicationTests {
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        JwtTestKeys.registerKeyPair(registry);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AccountStatusHistoryRepository statusHistory;

    @MockBean
    private JavaMailSender mailSender;

    @BeforeEach
    void configureMailSender() {
        when(mailSender.createMimeMessage())
                .thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void registersAndAuthenticatesWithEmailAndPhoneWithoutReturningPasswordHash() throws Exception {
        String registration = """
                {
                  "email": "customer@example.com",
                  "phoneNumber": "+84901234567",
                  "username": "customer_1",
                  "fullName": "Khách hàng",
                  "password": "StrongPass123",
                  "role": "CUSTOMER"
                }
                """;
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", is("CUSTOMER")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.verificationCode").doesNotExist())
                .andExpect(jsonPath("$.emailVerificationCodeHash").doesNotExist());
        String code = captureVerificationCode();
        org.junit.jupiter.api.Assertions.assertFalse(
                accounts.findByEmailIgnoreCase("customer@example.com").orElseThrow().isEmailVerified());
        org.junit.jupiter.api.Assertions.assertNotEquals(
                "StrongPass123",
                accounts.findByEmailIgnoreCase("customer@example.com").orElseThrow().getPasswordHash());

        String login = """
                {"identifier":"customer@example.com","password":"StrongPass123"}
                """;
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", containsString("Email chưa được xác thực")));

        mockMvc.perform(post("/api/auth/email-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"customer@example.com\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(
                accounts.findByEmailIgnoreCase("customer@example.com").orElseThrow().isEmailVerified());

        String token = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.phoneNumber", is("+84901234567")))
                .andExpect(jsonPath("$.account.passwordHash").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString()
                .replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("customer_1")));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"+84901234567","password":"StrongPass123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email", is("customer@example.com")));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"+84901234567","password":"WrongPassword"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsDuplicateIdentifiersAndAdminSelfRegistration() throws Exception {
        String registration = """
                {
                  "email": "provider@example.com",
                  "phoneNumber": "+84909876543",
                  "username": "provider_1",
                  "fullName": "Nhà cung cấp",
                  "password": "StrongPass123",
                  "role": "PROVIDER"
                }
                """;
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration.replace("\"PROVIDER\"", "\"ADMIN\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsFieldSpecificMessagesWhenRegistrationValidationFails() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email",
                                  "phoneNumber": "0123",
                                  "username": "x",
                                  "fullName": "",
                                  "password": "short",
                                  "role": "CUSTOMER"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Vui lòng kiểm tra lại thông tin đã nhập.")))
                .andExpect(jsonPath("$.errors.email", is("Email không đúng định dạng.")))
                .andExpect(jsonPath("$.errors.phoneNumber", is("Số điện thoại không đúng định dạng.")))
                .andExpect(jsonPath("$.errors.username", is("Tên đăng nhập phải có 3-40 ký tự gồm chữ, số, dấu chấm, gạch dưới hoặc gạch ngang.")))
                .andExpect(jsonPath("$.errors.fullName", is("Họ và tên không được để trống.")))
                .andExpect(jsonPath("$.errors.password", is("Mật khẩu phải có từ 8 đến 128 ký tự.")));
    }

    @Test
    void explainsWhenPasswordExceedsBcryptByteLimit() throws Exception {
        String request = """
                {
                  "email": "byte-limit@example.com",
                  "phoneNumber": "+84901112233",
                  "username": "byte_limit_user",
                  "fullName": "Byte Limit",
                  "password": "%s",
                  "role": "CUSTOMER"
                }
                """.formatted("ă".repeat(40));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Mật khẩu không được vượt quá 72 byte.")));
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

    private void registerCustomer(String email, String phone, String username) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","phoneNumber":"%s","username":"%s",
                                 "fullName":"Email Verification","password":"StrongPass123","role":"CUSTOMER"}
                                """.formatted(email, phone, username)))
                .andExpect(status().isOk());
    }

    private String captureVerificationCode() throws Exception {
        ArgumentCaptor<MimeMessage> emailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(emailCaptor.capture());
        String emailBody = emailCaptor.getValue().getContent().toString();
        java.util.regex.Matcher codeMatch = java.util.regex.Pattern
                .compile("Mã xác thực email của bạn là: ([0-9]{8})")
                .matcher(emailBody);
        org.junit.jupiter.api.Assertions.assertTrue(codeMatch.find());
        return codeMatch.group(1);
    }

    private static String token(UUID id, String role) {
        return JwtTestKeys.token(id, role, "Admin");
    }
}
