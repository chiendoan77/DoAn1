package com.doan1.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AuthRateLimitFilterTests {
    @Test
    void rejectsEleventhAuthRequestWithTooManyRequests() {
        AuthRateLimitFilter filter = new AuthRateLimitFilter();
        List<MockServerWebExchange> exchanges = new ArrayList<>();
        GatewayFilterChain chain = exchange -> Mono.empty();

        for (int i = 0; i < 11; i++) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post("/api/auth/login").build());
            exchanges.add(exchange);
            filter.filter(exchange, chain).block();
        }

        assertNull(exchanges.get(9).getResponse().getStatusCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchanges.get(10).getResponse().getStatusCode());
        assertEquals("60", exchanges.get(10).getResponse().getHeaders().getFirst("Retry-After"));
    }
}
