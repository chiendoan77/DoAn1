package com.doan1.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.doan1.identity.entity.Account;
import com.doan1.identity.entity.RefreshToken;
import com.doan1.identity.enums.Role;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.repository.RefreshTokenRepository;
import com.doan1.identity.service.RefreshTokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RefreshTokenServiceTests {
  private RefreshTokenRepository refreshTokens;
  private AccountRepository accounts;
  private RefreshTokenService service;

  @BeforeEach
  void setUp() {
    refreshTokens = mock(RefreshTokenRepository.class);
    accounts = mock(AccountRepository.class);
    service = new RefreshTokenService(refreshTokens, accounts, 30, Clock.systemUTC());
  }

  @Test
  void rotatesTokenAndKeepsItsFamily() throws Exception {
    Instant now = Instant.now();
    Account account =
        new Account(
            "customer@example.com",
            "+84901234567",
            "customer",
            "Customer",
            "hash",
            Role.CUSTOMER,
            true,
            now);
    UUID accountId = account.getId();
    UUID familyId = UUID.randomUUID();
    String oldValue = "old-refresh-token";
    RefreshToken current =
        new RefreshToken(accountId, familyId, hash(oldValue), now.plusSeconds(600), now);
    when(refreshTokens.findByTokenHashForUpdate(hash(oldValue))).thenReturn(Optional.of(current));
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(refreshTokens.save(any(RefreshToken.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    RefreshTokenService.IssuedToken replacement = service.rotate(oldValue);

    assertEquals(accountId, replacement.accountId());
    assertNotEquals(oldValue, replacement.value());
    assertEquals(30L * 24 * 60 * 60, replacement.expiresIn());
    assertTrue(current.isRevoked());
    var savedToken = org.mockito.ArgumentCaptor.forClass(RefreshToken.class);
    verify(refreshTokens).save(savedToken.capture());
    assertEquals(familyId, savedToken.getValue().getFamilyId());
  }

  @Test
  void revokesAnActiveTokenFamilyAndReturnsItsAccount() throws Exception {
    UUID accountId = UUID.randomUUID();
    UUID familyId = UUID.randomUUID();
    String rawToken = "active-refresh-token";
    Instant now = Instant.now();
    RefreshToken token =
        new RefreshToken(accountId, familyId, hash(rawToken), now.plusSeconds(600), now);
    when(refreshTokens.findByTokenHashForUpdate(hash(rawToken))).thenReturn(Optional.of(token));

    Optional<UUID> revokedAccount = service.revoke(rawToken);

    assertEquals(Optional.of(accountId), revokedAccount);
    verify(refreshTokens).revokeActiveFamily(eq(familyId), any(Instant.class));
  }

  @Test
  void rejectsExpiredTokenAndMarksItRevoked() throws Exception {
    String rawToken = "expired-refresh-token";
    Instant now = Instant.now();
    RefreshToken token =
        new RefreshToken(
            UUID.randomUUID(), UUID.randomUUID(), hash(rawToken), now.minusSeconds(1), now);
    when(refreshTokens.findByTokenHashForUpdate(hash(rawToken))).thenReturn(Optional.of(token));

    ResponseStatusException exception =
        assertThrows(ResponseStatusException.class, () -> service.rotate(rawToken));

    assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    assertTrue(token.isRevoked());
  }

  @Test
  void revokingPreviouslyUsedTokenRevokesItsRemainingFamily() throws Exception {
    String rawToken = "replayed-refresh-token";
    UUID familyId = UUID.randomUUID();
    Instant now = Instant.now();
    RefreshToken token =
        new RefreshToken(UUID.randomUUID(), familyId, hash(rawToken), now.plusSeconds(600), now);
    token.revoke(now);
    when(refreshTokens.findByTokenHashForUpdate(hash(rawToken))).thenReturn(Optional.of(token));

    assertThrows(RefreshTokenService.TokenReuseException.class, () -> service.rotate(rawToken));

    verify(refreshTokens).revokeActiveFamily(eq(familyId), any(Instant.class));
  }

  private static String hash(String token) throws Exception {
    byte[] digest =
        MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
    return HexFormat.of().formatHex(digest);
  }
}
