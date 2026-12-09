package com.doan1.identity.service;

import com.doan1.identity.dto.request.LoginRequest;
import com.doan1.identity.dto.request.RegisterRequest;
import com.doan1.identity.dto.request.ResendEmailVerificationRequest;
import com.doan1.identity.dto.request.VerifyEmailRequest;
import com.doan1.identity.dto.response.AccountResponse;
import com.doan1.identity.dto.response.EmailVerificationResponse;
import com.doan1.identity.dto.response.LoginResponse;

import jakarta.servlet.http.HttpServletRequest;

public interface AuthService {
    AccountResponse register(RegisterRequest input);

    boolean verifyEmail(VerifyEmailRequest request);

    EmailVerificationResponse resendEmailVerification(ResendEmailVerificationRequest request);

    LoginResponse login(LoginRequest input);

    LoginResponse refresh(String refreshToken);

    void logout(String refreshToken);

    AccountResponse currentAccount(HttpServletRequest request);

    com.doan1.identity.dto.response.ForgotPasswordResponse forgotPassword(com.doan1.identity.dto.request.ForgotPasswordRequest request);

    void resetPassword(com.doan1.identity.dto.request.ResetPasswordRequest request);
}
