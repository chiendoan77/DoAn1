package com.doan1.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.security.test.JwtTestKeys;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;

class RequiresRoleInterceptorTests {

  private RequiresRoleInterceptor interceptor;

  @BeforeEach
  void setUp() throws Exception {
    java.security.KeyPairGenerator generator = java.security.KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    var keyPair = generator.generateKeyPair();
    String pubBase64 =
        java.util.Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());

    // Instead of generating a new key pair that doesn't match JwtTestKeys, use reflection or
    // JwtTestKeys public key:
    java.lang.reflect.Field field = JwtTestKeys.class.getDeclaredField("KEY_PAIR");
    field.setAccessible(true);
    java.security.KeyPair testKeyPair = (java.security.KeyPair) field.get(null);
    String testPubBase64 =
        java.util.Base64.getEncoder().encodeToString(testKeyPair.getPublic().getEncoded());

    JwtPrincipalService jwtPrincipalService = new JwtPrincipalService(testPubBase64);
    interceptor = new RequiresRoleInterceptor(jwtPrincipalService);
  }

  static class DummyController {
    @RequiresRole(Roles.ADMIN)
    public void adminOnly() {}

    @RequiresRole({Roles.ADMIN, Roles.PROVIDER})
    public void adminOrProvider() {}

    public void openEndpoint() {}
  }

  @Test
  void passesWhenRoleMatches() throws Exception {
    DummyController controller = new DummyController();
    HandlerMethod handler = new HandlerMethod(controller, "adminOnly");

    String token = JwtTestKeys.token(UUID.randomUUID(), Roles.ADMIN, "Admin User");
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + token);
    MockHttpServletResponse response = new MockHttpServletResponse();

    boolean result = interceptor.preHandle(request, response, handler);
    assertTrue(result);
  }

  @Test
  void throwsForbiddenWhenRoleMismatch() throws Exception {
    DummyController controller = new DummyController();
    HandlerMethod handler = new HandlerMethod(controller, "adminOnly");

    String token = JwtTestKeys.token(UUID.randomUUID(), Roles.CUSTOMER, "Customer User");
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + token);
    MockHttpServletResponse response = new MockHttpServletResponse();

    ResponseStatusException ex =
        assertThrows(
            ResponseStatusException.class, () -> interceptor.preHandle(request, response, handler));
    assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
  }

  @Test
  void passesWhenNoAnnotationPresent() throws Exception {
    DummyController controller = new DummyController();
    HandlerMethod handler = new HandlerMethod(controller, "openEndpoint");

    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    boolean result = interceptor.preHandle(request, response, handler);
    assertTrue(result);
  }
}
