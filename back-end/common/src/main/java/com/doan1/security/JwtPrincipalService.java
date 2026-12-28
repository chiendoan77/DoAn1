package com.doan1.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.HttpServletRequest;
import java.security.PublicKey;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class JwtPrincipalService {

  private final PublicKey verificationKey;

  public JwtPrincipalService(@Value("${security.jwt.public-key-base64}") String publicKey) {
    this.verificationKey = RsaJwtKeyLoader.publicKey(publicKey);
  }

  public Principal current(HttpServletRequest request) {
    return authenticate(request);
  }

  public Principal authenticate(HttpServletRequest request) {
    return authenticateBearer(request.getHeader("Authorization")).principal();
  }

  public AuthenticatedToken authenticateBearer(String header) {
    if (header == null || !header.startsWith("Bearer ")) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
    }
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(verificationKey)
              .requireIssuer("doan1-identity")
              .requireAudience("doan1-platform")
              .build()
              .parseSignedClaims(header.substring(7))
              .getPayload();
      var principal =
          new Principal(
              UUID.fromString(claims.getSubject()),
              claims.get("name", String.class),
              claims.get("role", String.class));
      return new AuthenticatedToken(
          principal, claims.getExpiration() == null ? null : claims.getExpiration().toInstant());
    } catch (JwtException | IllegalArgumentException exception) {
      throw new ResponseStatusException(
          HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không hợp lệ hoặc đã hết hạn.");
    }
  }

  public record Principal(UUID accountId, String fullName, String role) {}

  public record AuthenticatedToken(Principal principal, Instant expiresAt) {}
}
