package com.doan1.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SecurityHeadersFilterTests {
    @Test
    void addsSecurityHeadersToResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/").build());
        GatewayFilterChain chain = currentExchange -> currentExchange.getResponse().setComplete();

        new SecurityHeadersFilter().filter(exchange, chain).block();

        assertEquals("nosniff",
                exchange.getResponse().getHeaders().getFirst("X-Content-Type-Options"));
        assertEquals("DENY", exchange.getResponse().getHeaders().getFirst("X-Frame-Options"));
        assertEquals("no-referrer",
                exchange.getResponse().getHeaders().getFirst("Referrer-Policy"));
        assertEquals("max-age=31536000; includeSubDomains",
                exchange.getResponse().getHeaders().getFirst("Strict-Transport-Security"));
    }
}
