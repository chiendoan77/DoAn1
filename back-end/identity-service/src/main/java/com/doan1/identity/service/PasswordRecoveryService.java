package com.doan1.identity.service;

import com.doan1.api.BusinessException;
import com.doan1.api.ErrorCode;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.repository.PasswordResetTokenRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordRecoveryService {
  private final AccountRepository accounts;
  private final RefreshTokenService refreshTokens;
  private final PasswordResetTokenRepository resetTokens;
  private final PasswordResetEmailSender resetEmail;
  private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
  private final Clock clock;

  public PasswordRecoveryService(
      AccountRepository accounts,
      RefreshTokenService refreshTokens,
      PasswordResetTokenRepository resetTokens,
      PasswordResetEmailSender resetEmail,
      Clock clock) {
    this.accounts = accounts;
    this.refreshTokens = refreshTokens;
    this.resetTokens = resetTokens;
    this.resetEmail = resetEmail;
    this.clock = clock;
  }

  @Transactional
  public com.doan1.identity.dto.response.ForgotPasswordResponse forgotPassword(
      com.doan1.identity.dto.request.ForgotPasswordRequest request) {
    String identifier = request.identifier().trim();
    Account account =
        identifier.contains("@")
            ? accounts.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT)).orElse(null)
            : accounts.findByPhoneNumber(AccountInputs.normalizePhone(identifier)).orElse(null);

    // Enumeration protection: return identical generic message whether account exists or not
    String genericMessage =
        "Nếu tài khoản tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được xử lý.";
    if (account == null || account.getStatus() != AccountStatus.ACTIVE || !resetEmail.isEnabled()) {
      return new com.doan1.identity.dto.response.ForgotPasswordResponse(genericMessage);
    }

    String rawToken = UUID.randomUUID().toString().replace("-", "");
    String tokenHash = hashToken(rawToken);
    Instant now = clock.instant();
    Instant expiresAt = now.plus(java.time.Duration.ofHours(1));

    resetTokens.save(
        new com.doan1.identity.entity.PasswordResetToken(
            account.getId(), tokenHash, expiresAt, now));
    try {
      resetEmail.send(account.getEmail(), account.getFullName(), rawToken);
    } catch (RuntimeException exception) {
      resetTokens.deleteByTokenHash(tokenHash);
      org.slf4j.LoggerFactory.getLogger(PasswordRecoveryService.class)
          .warn("Password reset email could not be delivered.");
    }
    return new com.doan1.identity.dto.response.ForgotPasswordResponse(genericMessage);
  }

  @Transactional
  public void resetPassword(com.doan1.identity.dto.request.ResetPasswordRequest request) {
    String tokenHash = hashToken(request.token().trim());
    com.doan1.identity.entity.PasswordResetToken resetToken =
        resetTokens
            .findByTokenHash(tokenHash)
            .orElseThrow(
                () ->
                    new BusinessException(
                        ErrorCode.VALIDATION_FAILED,
                        "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn."));

    if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(clock.instant())) {
      throw new BusinessException(
          ErrorCode.VALIDATION_FAILED, "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
    }

    AccountInputs.requirePasswordWithinBcryptLimit(request.newPassword());
    Account account =
        accounts
            .findById(resetToken.getAccountId())
            .orElseThrow(
                () -> new BusinessException(ErrorCode.NOT_FOUND, "Tài khoản không tồn tại."));

    account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    resetToken.setUsed(true);
    refreshTokens.revokeAndDeleteAllForAccount(account.getId());
  }

  private static String hashToken(String rawToken) {
    try {
      java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
      StringBuilder hexString = new StringBuilder();
      for (byte b : hash) {
        String hex = Integer.toHexString(0xff & b);
        if (hex.length() == 1) hexString.append('0');
        hexString.append(hex);
      }

      return hexString.toString();
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 algorithm not available", e);
    }
  }
}
