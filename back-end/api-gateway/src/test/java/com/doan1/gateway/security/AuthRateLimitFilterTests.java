package com.doan1.gateway.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

class AuthRateLimitFilterTests {
  @Test
  void rejectsEleventhAuthRequestWithTooManyRequests() {
    AuthRateLimitFilter filter = new AuthRateLimitFilter(java.time.Clock.systemUTC());
    List<MockServerWebExchange> exchanges = new ArrayList<>();
    GatewayFilterChain chain = exchange -> Mono.empty();

    for (int i = 0; i < 11; i++) {
      MockServerWebExchange exchange =
          MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login").build());
      exchanges.add(exchange);
      filter.filter(exchange, chain).block();
    }

    assertNull(exchanges.get(9).getResponse().getStatusCode());
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchanges.get(10).getResponse().getStatusCode());
    assertEquals("60", exchanges.get(10).getResponse().getHeaders().getFirst("Retry-After"));
  }

  private static final GatewayFilterChain CHAIN = exchange -> Mono.empty();

  private static MockServerWebExchange loginFrom(String forwardedFor) {
    MockServerHttpRequest.BodyBuilder request = MockServerHttpRequest.post("/api/auth/login");
    if (forwardedFor != null) request.header("X-Forwarded-For", forwardedFor);
    return MockServerWebExchange.from(request.build());
  }

  @Test
  void eachForwardedClientHasItsOwnBucket() {
    AuthRateLimitFilter filter = new AuthRateLimitFilter(java.time.Clock.systemUTC());
    for (int i = 0; i < 10; i++) {
      filter.filter(loginFrom("203.0.113.1"), CHAIN).block();
    }

    MockServerWebExchange blocked = loginFrom("203.0.113.1");
    filter.filter(blocked, CHAIN).block();
    MockServerWebExchange otherClient = loginFrom("203.0.113.2");
    filter.filter(otherClient, CHAIN).block();

    assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getResponse().getStatusCode());
    assertNull(otherClient.getResponse().getStatusCode());
  }

  @Test
  void usesTheLastForwardedAddressSoClientCannotSpoofIt() {
    AuthRateLimitFilter filter = new AuthRateLimitFilter(java.time.Clock.systemUTC());
    for (int i = 0; i < 10; i++) {
      // The client rotates the leading (spoofable) value; the trusted proxy appends the real one.
      filter.filter(loginFrom("10.0." + i + ".1, 198.51.100.7"), CHAIN).block();
    }

    MockServerWebExchange blocked = loginFrom("10.0.99.1, 198.51.100.7");
    filter.filter(blocked, CHAIN).block();

    assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getResponse().getStatusCode());
  }

  @Test
  void expiredKeysAreEvictedAndRequestsAllowedAgainAfterTheWindow() {
    AtomicLong clock = new AtomicLong(1_000);
    AuthRateLimitFilter filter = new AuthRateLimitFilter(clock::get);
    for (int i = 0; i < 10; i++) {
      filter.filter(loginFrom("203.0.113." + i), CHAIN).block();
    }
    assertEquals(10, filter.trackedKeys());

    clock.addAndGet(61);
    MockServerWebExchange fresh = loginFrom("198.51.100.200");
    filter.filter(fresh, CHAIN).block();

    assertNull(fresh.getResponse().getStatusCode());
    assertEquals(1, filter.trackedKeys());
  }
}
