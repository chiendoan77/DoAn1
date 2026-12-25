package com.doan1.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.Role;
import com.doan1.identity.security.JwtTokenService;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

class JwtTokenServiceTests {
  private KeyPair keyPair;

  @BeforeEach
  void setUp() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keyPair = generator.generateKeyPair();
  }

  @Test
  void issuesAndAuthenticatesTokenWithAccountClaims() {
    JwtTokenService service = service(60);
    Account account =
        new Account(
            "customer@example.com",
            "+84901234567",
            "customer",
            "Customer Name",
            "password-hash",
            Role.CUSTOMER,
            true,
            java.time.Instant.now());

    JwtTokenService.Principal principal = service.authenticate(request(service.issue(account)));

    assertEquals(account.getId(), principal.accountId());
    assertEquals(Role.CUSTOMER, principal.role());
    assertEquals("Customer Name", principal.fullName());
    assertEquals(60, service.ttlSeconds());
  }

  @Test
  void rejectsExpiredTokens() {
    JwtTokenService service = service(-1);
    Account account =
        new Account(
            "customer@example.com",
            "+84901234567",
            "customer",
            "Customer Name",
            "password-hash",
            Role.CUSTOMER,
            true,
            java.time.Instant.now());

    ResponseStatusException exception =
        assertThrows(
            ResponseStatusException.class,
            () -> service.authenticate(request(service.issue(account))));

    assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
  }

  @Test
  void rejectsMalformedTokensAndMissingAuthorization() {
    JwtTokenService service = service(60);

    ResponseStatusException malformed =
        assertThrows(
            ResponseStatusException.class, () -> service.authenticate(request("not-a-jwt")));
    ResponseStatusException missing =
        assertThrows(
            ResponseStatusException.class,
            () -> service.authenticate(new MockHttpServletRequest()));

    assertEquals(HttpStatus.UNAUTHORIZED, malformed.getStatusCode());
    assertEquals(HttpStatus.UNAUTHORIZED, missing.getStatusCode());
  }

  private JwtTokenService service(long ttlSeconds) {
    return new JwtTokenService(
        Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()),
        Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()),
        ttlSeconds,
        java.time.Clock.systemUTC());
  }

  private static MockHttpServletRequest request(String token) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + token);
    return request;
  }
}
