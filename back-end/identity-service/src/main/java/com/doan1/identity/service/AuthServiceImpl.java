package com.doan1.identity.service;

import com.doan1.api.CodedResponseStatusException;
import com.doan1.api.ErrorCode;
import com.doan1.identity.dto.request.LoginRequest;
import com.doan1.identity.dto.request.RegisterRequest;
import com.doan1.identity.dto.request.ResendEmailVerificationRequest;
import com.doan1.identity.dto.request.VerifyEmailRequest;
import com.doan1.identity.dto.response.AccountResponse;
import com.doan1.identity.dto.response.EmailVerificationResponse;
import com.doan1.identity.dto.response.LoginResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.enums.Role;
import com.doan1.identity.mapper.AccountMapper;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.security.JwtTokenService;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthServiceImpl implements AuthService {
  private static final Duration EMAIL_VERIFICATION_TTL = Duration.ofMinutes(10);
  private static final Duration EMAIL_VERIFICATION_RESEND_DELAY = Duration.ofSeconds(60);
  private static final int MAX_EMAIL_VERIFICATION_ATTEMPTS = 5;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final AccountRepository accounts;
  private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
  private final JwtTokenService tokens;
  private final RefreshTokenService refreshTokens;
  private final com.doan1.identity.repository.PasswordResetTokenRepository resetTokens;
  private final PasswordResetEmailSender resetEmail;
  private final EmailVerificationEmailSender emailVerificationEmail;
  private final LoginAttemptService loginAttempts;
  private final Clock clock;

  public AuthServiceImpl(
      AccountRepository accounts,
      JwtTokenService tokens,
      RefreshTokenService refreshTokens,
      com.doan1.identity.repository.PasswordResetTokenRepository resetTokens,
      PasswordResetEmailSender resetEmail,
      EmailVerificationEmailSender emailVerificationEmail,
      LoginAttemptService loginAttempts,
      Clock clock) {
    this.accounts = accounts;
    this.tokens = tokens;
    this.refreshTokens = refreshTokens;
    this.resetTokens = resetTokens;
    this.resetEmail = resetEmail;
    this.emailVerificationEmail = emailVerificationEmail;
    this.loginAttempts = loginAttempts;
    this.clock = clock;
  }

  @Override
  @Transactional
  public AccountResponse register(RegisterRequest request) {
    requirePasswordWithinBcryptLimit(request.password());
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    String phone = normalizePhone(request.phoneNumber());
    String username = request.username().trim();
    Role role = parseRegistrationRole(request.role());

    if (accounts.existsByEmailIgnoreCase(email)
        || accounts.existsByPhoneNumber(phone)
        || accounts.existsByUsernameIgnoreCase(username)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Email, số điện thoại hoặc tên đăng nhập đã được sử dụng.");
    }

    Account account =
        accounts.save(
            new Account(
                email,
                phone,
                username,
                request.fullName().trim(),
                passwordEncoder.encode(request.password()),
                role,
                false,
                clock.instant()));
    String code = newEmailVerificationCode();
    Instant now = clock.instant();
    account.issueEmailVerificationCode(
        passwordEncoder.encode(code), now.plus(EMAIL_VERIFICATION_TTL), now);
    try {
      emailVerificationEmail.send(account.getEmail(), account.getFullName(), code);
    } catch (RuntimeException exception) {
      org.slf4j.LoggerFactory.getLogger(AuthServiceImpl.class)
          .warn("Registration email verification could not be delivered.");
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Không thể gửi mã xác thực email. Vui lòng thử lại sau.");
    }
    return AccountMapper.toResponse(account);
  }

  @Override
  @Transactional
  public boolean verifyEmail(VerifyEmailRequest request) {
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    Account account = accounts.findByEmailIgnoreCaseForUpdate(email).orElse(null);
    if (account == null) {
      return false;
    }
    if (account.isEmailVerified()) {
      return true;
    }

    Instant now = clock.instant();
    if (account.getEmailVerificationCodeHash() == null
        || account.getEmailVerificationExpiresAt() == null
        || !now.isBefore(account.getEmailVerificationExpiresAt())) {
      account.clearEmailVerificationCode();
      return false;
    }
    if (!passwordEncoder.matches(request.code(), account.getEmailVerificationCodeHash())) {
      account.incrementEmailVerificationAttempts();
      if (account.getEmailVerificationAttempts() >= MAX_EMAIL_VERIFICATION_ATTEMPTS) {
        account.clearEmailVerificationCode();
      }
      return false;
    }

    account.markEmailVerified();
    return true;
  }

  @Override
  @Transactional
  public EmailVerificationResponse resendEmailVerification(ResendEmailVerificationRequest request) {
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    Account account = accounts.findByEmailIgnoreCaseForUpdate(email).orElse(null);
    if (account != null
        && !account.isEmailVerified()
        && (account.getEmailVerificationSentAt() == null
            || !clock
                .instant()
                .isBefore(
                    account.getEmailVerificationSentAt().plus(EMAIL_VERIFICATION_RESEND_DELAY)))) {
      String code = newEmailVerificationCode();
      try {
        emailVerificationEmail.send(account.getEmail(), account.getFullName(), code);
        Instant now = clock.instant();
        account.issueEmailVerificationCode(
            passwordEncoder.encode(code), now.plus(EMAIL_VERIFICATION_TTL), now);
      } catch (RuntimeException exception) {
        org.slf4j.LoggerFactory.getLogger(AuthServiceImpl.class)
            .warn("Email verification resend could not be delivered.");
      }
    }
    return new EmailVerificationResponse(
        "Nếu tài khoản cần xác thực, mã sẽ được gửi đến email đã đăng ký.");
  }

  @Override
  public LoginResponse login(LoginRequest request) {
    String identifier = request.identifier().trim();
    Account account =
        identifier.contains("@")
            ? accounts.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT)).orElse(null)
            : accounts.findByPhoneNumber(normalizePhone(identifier)).orElse(null);

    // Luôn trả lỗi giống nhau để chống dò tài khoản; kiểm tra lockout riêng
    if (account == null) {
      throw new ResponseStatusException(
          HttpStatus.UNAUTHORIZED, "Thông tin đăng nhập không chính xác.");
    }

    if (account.isTemporarilyLocked(clock.instant())) {
      throw new CodedResponseStatusException(
          HttpStatus.TOO_MANY_REQUESTS,
          "Tài khoản tạm thời bị khóa do nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau.",
          ErrorCode.ACCOUNT_LOCKED);
    }

    if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
      // Ghi counter trong transaction riêng (bean khác) để không bị rollback cùng lỗi
      loginAttempts.recordFailure(account.getId());
      throw new ResponseStatusException(
          HttpStatus.UNAUTHORIZED, "Thông tin đăng nhập không chính xác.");
    }

    if (!account.isEmailVerified()) {
      throw new CodedResponseStatusException(
          HttpStatus.FORBIDDEN,
          "Email chưa được xác thực. Vui lòng nhập mã 8 số đã gửi.",
          ErrorCode.EMAIL_NOT_VERIFIED);
    }

    if (account.getStatus() != AccountStatus.ACTIVE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị tạm ngưng.");
    }

    // Đăng nhập thành công — reset failed attempts
    loginAttempts.recordSuccess(account.getId());

    RefreshTokenService.IssuedToken refresh = refreshTokens.issue(account.getId());
    // Reload account to get fresh state after recordSuccess
    account = accounts.findById(account.getId()).orElse(account);
    return response(account, refresh);
  }

  @Override
  public LoginResponse refresh(String refreshToken) {
    RefreshTokenService.IssuedToken rotated = refreshTokens.rotate(refreshToken);
    Account account =
        accounts
            .findById(rotated.accountId())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
    return response(account, rotated);
  }

  @Override
  @Transactional
  public void logout(String refreshToken) {
    refreshTokens
        .revoke(refreshToken)
        .flatMap(accounts::findById)
        .filter(account -> account.getRole() == Role.ADMIN)
        .ifPresent(
            account -> {
              refreshTokens.revokeAndDeleteAllForAccount(account.getId());
            });
  }

  @Override
  @Transactional(readOnly = true)
  public AccountResponse currentAccount(HttpServletRequest request) {
    UUID accountId = tokens.authenticate(request).accountId();
    Account account =
        accounts
            .findById(accountId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
    if (account.getStatus() != AccountStatus.ACTIVE) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản đã bị tạm ngưng.");
    }
    return AccountMapper.toResponse(account);
  }

  @Override
  @Transactional
  public com.doan1.identity.dto.response.ForgotPasswordResponse forgotPassword(
      com.doan1.identity.dto.request.ForgotPasswordRequest request) {
    String identifier = request.identifier().trim();
    Account account =
        identifier.contains("@")
            ? accounts.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT)).orElse(null)
            : accounts.findByPhoneNumber(normalizePhone(identifier)).orElse(null);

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
      org.slf4j.LoggerFactory.getLogger(AuthServiceImpl.class)
          .warn("Password reset email could not be delivered.");
    }
    return new com.doan1.identity.dto.response.ForgotPasswordResponse(genericMessage);
  }

  @Override
  @Transactional
  public void resetPassword(com.doan1.identity.dto.request.ResetPasswordRequest request) {
    String tokenHash = hashToken(request.token().trim());
    com.doan1.identity.entity.PasswordResetToken resetToken =
        resetTokens
            .findByTokenHash(tokenHash)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn."));

    if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(clock.instant())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
    }

    requirePasswordWithinBcryptLimit(request.newPassword());
    Account account =
        accounts
            .findById(resetToken.getAccountId())
            .orElseThrow(
                () ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Tài khoản không tồn tại."));

    account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    resetToken.setUsed(true);
    refreshTokens.revokeAndDeleteAllForAccount(account.getId());
  }

  /** BCrypt chỉ dùng 72 byte đầu; chặn sớm thay vì để mật khẩu bị cắt hoặc lỗi 500. */
  private static void requirePasswordWithinBcryptLimit(String password) {
    if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Mật khẩu không được vượt quá 72 byte.");
    }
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

  private static String newEmailVerificationCode() {
    return String.format(Locale.ROOT, "%08d", SECURE_RANDOM.nextInt(100_000_000));
  }

  private static Role parseRegistrationRole(String requestedRole) {
    try {
      Role role = Role.valueOf(requestedRole.trim().toUpperCase(Locale.ROOT));
      if (role == Role.ADMIN) {
        throw new IllegalArgumentException();
      }

      return role;
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vai trò đăng ký không hợp lệ.");
    }
  }

  private LoginResponse response(Account account, RefreshTokenService.IssuedToken refresh) {
    return new LoginResponse(
        tokens.issue(account),
        tokens.ttlSeconds(),
        refresh.value(),
        refresh.expiresIn(),
        AccountMapper.toResponse(account));
  }

  private static String normalizePhone(String phoneNumber) {
    return phoneNumber.replaceAll("[\\s()-]", "");
  }
}
