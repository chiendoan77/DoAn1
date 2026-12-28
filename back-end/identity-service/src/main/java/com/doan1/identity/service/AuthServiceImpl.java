package com.doan1.identity.service;

import com.doan1.api.BusinessException;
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
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
  private final EmailVerificationEmailSender emailVerificationEmail;
  private final LoginAttemptService loginAttempts;
  private final Clock clock;

  public AuthServiceImpl(
      AccountRepository accounts,
      JwtTokenService tokens,
      RefreshTokenService refreshTokens,
      EmailVerificationEmailSender emailVerificationEmail,
      LoginAttemptService loginAttempts,
      Clock clock) {
    this.accounts = accounts;
    this.tokens = tokens;
    this.refreshTokens = refreshTokens;
    this.emailVerificationEmail = emailVerificationEmail;
    this.loginAttempts = loginAttempts;
    this.clock = clock;
  }

  @Override
  @Transactional
  public AccountResponse register(RegisterRequest request) {
    AccountInputs.requirePasswordWithinBcryptLimit(request.password());
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    String phone = AccountInputs.normalizePhone(request.phoneNumber());
    String username = request.username().trim();
    Role role = parseRegistrationRole(request.role());

    if (accounts.existsByEmailIgnoreCase(email)
        || accounts.existsByPhoneNumber(phone)
        || accounts.existsByUsernameIgnoreCase(username)) {
      throw new BusinessException(
          ErrorCode.CONFLICT, "Email, số điện thoại hoặc tên đăng nhập đã được sử dụng.");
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
      throw new VerificationDeliveryException();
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
            : accounts.findByPhoneNumber(AccountInputs.normalizePhone(identifier)).orElse(null);

    // Luôn trả lỗi giống nhau để chống dò tài khoản; kiểm tra lockout riêng
    if (account == null) {
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "Thông tin đăng nhập không chính xác.");
    }

    if (account.isTemporarilyLocked(clock.instant())) {
      throw new BusinessException(
          ErrorCode.ACCOUNT_LOCKED,
          "Tài khoản tạm thời bị khóa do nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau.");
    }

    if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
      // Ghi counter trong transaction riêng (bean khác) để không bị rollback cùng lỗi
      loginAttempts.recordFailure(account.getId());
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "Thông tin đăng nhập không chính xác.");
    }

    if (!account.isEmailVerified()) {
      throw new BusinessException(
          ErrorCode.EMAIL_NOT_VERIFIED, "Email chưa được xác thực. Vui lòng nhập mã 8 số đã gửi.");
    }

    if (account.getStatus() != AccountStatus.ACTIVE) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản đã bị tạm ngưng.");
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
                    new BusinessException(ErrorCode.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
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
  public AccountResponse currentAccount(UUID accountId) {
    Account account =
        accounts
            .findById(accountId)
            .orElseThrow(
                () ->
                    new BusinessException(ErrorCode.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
    if (account.getStatus() != AccountStatus.ACTIVE) {
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "Tài khoản đã bị tạm ngưng.");
    }
    return AccountMapper.toResponse(account);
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
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Vai trò đăng ký không hợp lệ.");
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
}
