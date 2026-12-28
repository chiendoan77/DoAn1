package com.doan1.gateway.security;

import com.doan1.security.Roles;
import com.doan1.security.RsaJwtKeyLoader;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.security.PublicKey;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {
  private static final Set<String> PROTECTED_PREFIXES =
      Set.of(
          "/api/me",
          "/api/provider/",
          "/api/admin/",
          "/api/customer/",
          "/api/bookings",
          "/api/reviews",
          "/api/notifications");
  private final PublicKey verificationKey;

  public JwtGatewayFilter(@Value("${security.jwt.public-key-base64}") String publicKey) {
    verificationKey = RsaJwtKeyLoader.publicKey(publicKey);
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    // Drop matrix parameters (";x") so "/api/admin;x/..." is checked as "/api/admin/...",
    // which is how Spring MVC resolves it downstream.
    String path = exchange.getRequest().getURI().getPath().replaceAll(";[^/]*", "");
    if (exchange.getRequest().getMethod() == HttpMethod.OPTIONS
        || isPublicReviewRead(exchange.getRequest().getMethod(), path)
        || !requiresAuthentication(path)) {
      return chain.filter(exchange);
    }

    String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
    boolean backupSocket =
        HttpMethod.GET.equals(exchange.getRequest().getMethod())
            && "/api/admin/backups/ws".equals(exchange.getRequest().getURI().getRawPath())
            && "websocket".equalsIgnoreCase(exchange.getRequest().getHeaders().getUpgrade());
    if (backupSocket && header == null) {
      var cookie = exchange.getRequest().getCookies().getFirst("nhatot_session");
      if (cookie != null && exchange.getRequest().getHeaders().getOrigin() != null) {
        header = "Bearer " + cookie.getValue();
      }
    }
    if (header == null || !header.startsWith("Bearer ")) {
      exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
      return exchange.getResponse().setComplete();
    }
    Claims claims;
    try {
      claims = parseClaims(header.substring(7));
    } catch (JwtException | IllegalArgumentException exception) {
      exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
      return exchange.getResponse().setComplete();
    }
    if (!hasRequiredRole(path, claims.get("role", String.class))) {
      exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
      return exchange.getResponse().setComplete();
    }
    if (backupSocket) {
      String bearer = header;
      // Forward only the verified access token, never the browser's refresh cookie.
      exchange =
          exchange
              .mutate()
              .request(
                  request ->
                      request.headers(
                          headers -> {
                            headers.remove(HttpHeaders.COOKIE);
                            headers.set(HttpHeaders.AUTHORIZATION, bearer);
                          }))
              .build();
    }
    return chain.filter(exchange);
  }

  private Claims parseClaims(String token) {
    return Jwts.parser()
        .verifyWith(verificationKey)
        .requireIssuer("doan1-identity")
        .requireAudience("doan1-platform")
        .build()
        .parseSignedClaims(token)
        .getPayload();
  }

  private static boolean hasRequiredRole(String path, String role) {
    if (role == null) return false;
    if (path.startsWith("/api/admin/")) return Roles.ADMIN.equals(role);
    if (path.startsWith("/api/provider/")) return Roles.PROVIDER.equals(role);
    if (path.startsWith("/api/customer/")) return Roles.CUSTOMER.equals(role);
    return true;
  }

  // Public read of a provider's visible reviews; /api/reviews/mine and writes still need a token.
  private static boolean isPublicReviewRead(HttpMethod method, String path) {
    return HttpMethod.GET.equals(method) && path.startsWith("/api/reviews/target/");
  }

  private static boolean requiresAuthentication(String path) {
    return PROTECTED_PREFIXES.stream()
        .anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix));
  }

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE;
  }
}
