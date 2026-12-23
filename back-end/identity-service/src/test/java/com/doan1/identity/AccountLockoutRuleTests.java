package com.doan1.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.Role;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccountLockoutRuleTests {
  private static final Duration LOCK = Duration.ofMinutes(15);
  private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");

  private static Account account() {
    return new Account(
        "rule@example.com", "+84900000001", "rule_user", "Rule", "hash", Role.CUSTOMER, true, T0);
  }

  @Test
  void locksOnlyWhenTheFifthFailureIsReached() {
    Account account = account();
    for (int i = 0; i < 4; i++) {
      account.registerFailedLogin(T0, 5, LOCK);
    }
    assertNull(account.getLockedUntil());

    account.registerFailedLogin(T0, 5, LOCK);

    assertEquals(5, account.getFailedLoginAttempts());
    assertEquals(T0.plus(LOCK), account.getLockedUntil());
  }

  @Test
  void failureAfterTheLockExpiredStartsANewCountInsteadOfRelocking() {
    Account account = account();
    for (int i = 0; i < 5; i++) {
      account.registerFailedLogin(T0, 5, LOCK);
    }
    Instant afterExpiry = T0.plus(LOCK).plusSeconds(1);

    account.registerFailedLogin(afterExpiry, 5, LOCK);

    assertEquals(1, account.getFailedLoginAttempts());
    assertNull(account.getLockedUntil());
  }

  @Test
  void failureWhileStillLockedKeepsCountingAndExtendsNothingBeforeExpiry() {
    Account account = account();
    for (int i = 0; i < 5; i++) {
      account.registerFailedLogin(T0, 5, LOCK);
    }

    account.registerFailedLogin(T0.plusSeconds(60), 5, LOCK);

    assertEquals(6, account.getFailedLoginAttempts());
    assertTrue(account.getLockedUntil().isAfter(T0));
  }

  @Test
  void resetClearsCounterAndLock() {
    Account account = account();
    for (int i = 0; i < 5; i++) {
      account.registerFailedLogin(T0, 5, LOCK);
    }

    account.resetFailedLoginAttempts();

    assertEquals(0, account.getFailedLoginAttempts());
    assertNull(account.getLockedUntil());
    assertFalse(account.isTemporarilyLocked(T0));
  }
}
