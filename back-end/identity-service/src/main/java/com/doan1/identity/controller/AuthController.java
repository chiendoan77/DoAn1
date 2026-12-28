package com.doan1.identity.controller;

import com.doan1.identity.dto.request.LoginRequest;
import com.doan1.identity.dto.request.RefreshTokenRequest;
import com.doan1.identity.dto.request.RegisterRequest;
import com.doan1.identity.dto.request.ResendEmailVerificationRequest;
import com.doan1.identity.dto.request.VerifyEmailRequest;
import com.doan1.identity.dto.response.AccountResponse;
import com.doan1.identity.dto.response.EmailVerificationResponse;
import com.doan1.identity.dto.response.LoginResponse;
import com.doan1.identity.security.JwtTokenService;
import com.doan1.identity.service.AuthService;
import com.doan1.identity.service.PasswordRecoveryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AuthController {
  private final AuthService auth;

  private final PasswordRecoveryService recovery;
  private final JwtTokenService tokens;

  public AuthController(
      AuthService auth, PasswordRecoveryService recovery, JwtTokenService tokens) {
    this.tokens = tokens;
    this.recovery = recovery;
    this.auth = auth;
  }

  @PostMapping("/auth/register")
  public AccountResponse register(@Valid @RequestBody RegisterRequest request) {
    return auth.register(request);
  }

  @PostMapping("/auth/email-verification/verify")
  public EmailVerificationResponse verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
    if (!auth.verifyEmail(request)) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Mã xác thực không hợp lệ hoặc đã hết hạn. Hãy gửi mã mới.");
    }
    return new EmailVerificationResponse("Email đã được xác thực.");
  }

  @PostMapping("/auth/email-verification/resend")
  public EmailVerificationResponse resendEmailVerification(
      @Valid @RequestBody ResendEmailVerificationRequest request) {
    return auth.resendEmailVerification(request);
  }

  @PostMapping("/auth/login")
  public LoginResponse login(@Valid @RequestBody LoginRequest request) {
    return auth.login(request);
  }

  @PostMapping("/auth/refresh")
  public LoginResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
    return auth.refresh(request.refreshToken());
  }

  @PostMapping("/auth/logout")
  public void logout(@Valid @RequestBody RefreshTokenRequest request) {
    auth.logout(request.refreshToken());
  }

  @PostMapping("/auth/forgot-password")
  public com.doan1.identity.dto.response.ForgotPasswordResponse forgotPassword(
      @Valid @RequestBody com.doan1.identity.dto.request.ForgotPasswordRequest request) {
    return recovery.forgotPassword(request);
  }

  @PostMapping("/auth/reset-password")
  public void resetPassword(
      @Valid @RequestBody com.doan1.identity.dto.request.ResetPasswordRequest request) {
    recovery.resetPassword(request);
  }

  @GetMapping("/me")
  public AccountResponse currentAccount(HttpServletRequest request) {
    return auth.currentAccount(tokens.authenticate(request).accountId());
  }
}
