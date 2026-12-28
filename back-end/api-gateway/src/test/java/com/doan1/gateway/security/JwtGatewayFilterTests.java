package com.doan1.gateway.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

class JwtGatewayFilterTests {
  private static KeyPair keyPair;
  private static String publicKeyBase64;

  @BeforeAll
  static void generateKeyPair() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keyPair = generator.generateKeyPair();
    publicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
  }

  @Test
  void rejectsProtectedRequestWithoutToken() {
    MockServerWebExchange exchange = exchange("/api/me");
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(exchange, chain(chainCalled)).block();

    assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    assertFalse(chainCalled.get());
  }

  @Test
  void rejectsInvalidAndExpiredTokens() {
    MockServerWebExchange invalidExchange = exchange("/api/me", "invalid");
    MockServerWebExchange expiredExchange = exchange("/api/me", expiredToken());
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(invalidExchange, chain(chainCalled)).block();
    filter().filter(expiredExchange, chain(chainCalled)).block();

    assertEquals(HttpStatus.UNAUTHORIZED, invalidExchange.getResponse().getStatusCode());
    assertEquals(HttpStatus.UNAUTHORIZED, expiredExchange.getResponse().getStatusCode());
    assertFalse(chainCalled.get());
  }

  @Test
  void acceptsValidTokenForProtectedRequest() {
    MockServerWebExchange exchange = exchange("/api/me", token("CUSTOMER"));
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(exchange, chain(chainCalled)).block();

    assertTrue(chainCalled.get());
    assertNull(exchange.getResponse().getStatusCode());
  }

  @Test
  void passesPublicRequestWithoutToken() {
    MockServerWebExchange exchange = exchange("/api/auth/login");
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(exchange, chain(chainCalled)).block();

    assertTrue(chainCalled.get());
    assertNull(exchange.getResponse().getStatusCode());
  }

  @Test
  void passesPublicReviewReadWithoutToken() {
    MockServerWebExchange exchange = exchange("/api/reviews/target/" + UUID.randomUUID());
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(exchange, chain(chainCalled)).block();

    assertTrue(chainCalled.get());
    assertNull(exchange.getResponse().getStatusCode());
  }

  @Test
  void rejectsMatrixParameterPathThatResolvesToProtectedRoute() {
    MockServerWebExchange exchange = exchange("/api/admin;x=1/packages/pending");
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(exchange, chain(chainCalled)).block();

    assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    assertFalse(chainCalled.get());
  }

  @Test
  void rejectsOwnReviewReadAndReviewWritesWithoutToken() {
    MockServerWebExchange mineExchange = exchange("/api/reviews/mine");
    MockServerWebExchange postExchange =
        MockServerWebExchange.from(MockServerHttpRequest.post("/api/reviews").build());
    AtomicBoolean chainCalled = new AtomicBoolean();

    filter().filter(mineExchange, chain(chainCalled)).block();
    filter().filter(postExchange, chain(chainCalled)).block();

    assertEquals(HttpStatus.UNAUTHORIZED, mineExchange.getResponse().getStatusCode());
    assertEquals(HttpStatus.UNAUTHORIZED, postExchange.getResponse().getStatusCode());
    assertFalse(chainCalled.get());
  }

  @Test
  void neverUsesSessionCookieForRestOrSimilarPaths() {
    for (String path :
        new String[] {
          "/api/admin/backups/status",
          "/api/admin/backups/ws/",
          "/api/admin/backups/ws;x=1",
          "/api/admin/backups/ws"
        }) {
      var request =
          MockServerHttpRequest.get(path)
              .header("Origin", "https://localhost")
              .cookie(new org.springframework.http.HttpCookie("nhatot_session", token("ADMIN")));
      if (!path.endsWith("/ws")) request.header("Upgrade", "websocket");
      var exchange = MockServerWebExchange.from(request.build());
      filter().filter(exchange, chain(new AtomicBoolean())).block();
      assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }
  }

  @Test
  void backupSocketDoesNotFallBackFromInvalidAuthorizationOrAcceptNonAdminCookie() {
    for (boolean invalidHeader : new boolean[] {false, true}) {
      var request =
          MockServerHttpRequest.get("/api/admin/backups/ws")
              .header("Origin", "https://localhost")
              .header("Upgrade", "websocket")
              .cookie(
                  new org.springframework.http.HttpCookie(
                      "nhatot_session", token(invalidHeader ? "ADMIN" : "CUSTOMER")));
      if (invalidHeader) request.header("Authorization", "Bearer invalid");
      var exchange = MockServerWebExchange.from(request.build());
      filter().filter(exchange, chain(new AtomicBoolean())).block();
      assertEquals(
          invalidHeader ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN,
          exchange.getResponse().getStatusCode());
    }
  }

  private JwtGatewayFilter filter() {
    return new JwtGatewayFilter(publicKeyBase64);
  }

  private static MockServerWebExchange exchange(String path) {
    return MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
  }

  private static MockServerWebExchange exchange(String path, String token) {
    return MockServerWebExchange.from(
        MockServerHttpRequest.get(path).header("Authorization", "Bearer " + token).build());
  }

  private static GatewayFilterChain chain(AtomicBoolean called) {
    return exchange -> {
      called.set(true);
      return Mono.empty();
    };
  }

  private static String token(String role) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(UUID.randomUUID().toString())
        .issuer("doan1-identity")
        .audience()
        .add("doan1-platform")
        .and()
        .claim("role", role)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(60)))
        .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
        .compact();
  }

  private static String expiredToken() {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(UUID.randomUUID().toString())
        .issuer("doan1-identity")
        .audience()
        .add("doan1-platform")
        .and()
        .claim("role", "CUSTOMER")
        .issuedAt(Date.from(now.minusSeconds(120)))
        .expiration(Date.from(now.minusSeconds(60)))
        .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
        .compact();
  }
}
