package com.doan1.gateway.security;

import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import reactor.core.publisher.Mono;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private JwtGatewayFilter filter() {
        return new JwtGatewayFilter(publicKeyBase64);
    }

    private static MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
    }

    private static MockServerWebExchange exchange(String path, String token) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("Authorization", "Bearer " + token)
                .build());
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
                .audience().add("doan1-platform").and()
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
                .audience().add("doan1-platform").and()
                .claim("role", "CUSTOMER")
                .issuedAt(Date.from(now.minusSeconds(120)))
                .expiration(Date.from(now.minusSeconds(60)))
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }
}
