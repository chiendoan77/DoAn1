package com.doan1.identity.service;

import com.doan1.identity.repository.AccountRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Theo dõi số lần đăng nhập sai. Tách thành bean riêng để {@code REQUIRES_NEW} thực sự có hiệu lực
 * (gọi qua proxy) và khóa hàng tài khoản để các lần đăng nhập sai song song không bị đếm thiếu.
 */
@Service
public class LoginAttemptService {
  /** Số lần đăng nhập sai tối đa trước khi khóa tạm. */
  static final int MAX_FAILED_ATTEMPTS = 5;

  /** Thời gian khóa tạm sau khi vượt ngưỡng. */
  static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

  private final AccountRepository accounts;

  public LoginAttemptService(AccountRepository accounts) {
    this.accounts = accounts;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(UUID accountId) {
    accounts
        .findByIdForUpdate(accountId)
        .ifPresent(
            account ->
                account.registerFailedLogin(Instant.now(), MAX_FAILED_ATTEMPTS, LOCKOUT_DURATION));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordSuccess(UUID accountId) {
    accounts.findByIdForUpdate(accountId).ifPresent(account -> account.resetFailedLoginAttempts());
  }
}
