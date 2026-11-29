package com.doan1.identity.service;

import com.doan1.identity.dto.request.LoginRequest;
import com.doan1.identity.dto.request.RegisterRequest;
import com.doan1.identity.dto.response.AccountResponse;
import com.doan1.identity.dto.response.LoginResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.Role;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.mapper.AccountMapper;
import com.doan1.identity.repository.AccountRepository;
import com.doan1.identity.security.JwtTokenService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthServiceImpl implements AuthService {
    private final AccountRepository accounts;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtTokenService tokens;
    private final RefreshTokenService refreshTokens;
    private final com.doan1.identity.repository.PasswordResetTokenRepository resetTokens;

    public AuthServiceImpl(AccountRepository accounts, JwtTokenService tokens,
            RefreshTokenService refreshTokens,
            com.doan1.identity.repository.PasswordResetTokenRepository resetTokens) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
    }

    @Override
    @Transactional
    public AccountResponse register(RegisterRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu không được vượt quá 72 byte.");
        }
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

        Account account = accounts.save(new Account(
                email,
                phone,
                username,
                request.fullName().trim(),
                passwordEncoder.encode(request.password()),
                role));
        return AccountMapper.toResponse(account);
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();
        Account account = identifier.contains("@")
                ? accounts.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT)).orElse(null)
                : accounts.findByPhoneNumber(normalizePhone(identifier)).orElse(null);

        if (account == null || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Thông tin đăng nhập không chính xác.");
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị tạm ngưng.");
        }
        RefreshTokenService.IssuedToken refresh = refreshTokens.issue(account.getId());
        return response(account, refresh);
    }

    @Override
    public LoginResponse refresh(String refreshToken) {
        RefreshTokenService.IssuedToken rotated = refreshTokens.rotate(refreshToken);
        Account account = accounts.findById(rotated.accountId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
        return response(account, rotated);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken)
                .flatMap(accounts::findById)
                .filter(account -> account.getRole() == Role.ADMIN)
                .ifPresent(account -> {
                    refreshTokens.revokeAndDeleteAllForAccount(account.getId());
                });
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse currentAccount(HttpServletRequest request) {
        UUID accountId = tokens.authenticate(request).accountId();
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản không còn tồn tại."));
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
        Account account = identifier.contains("@")
                ? accounts.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT)).orElse(null)
                : accounts.findByPhoneNumber(normalizePhone(identifier)).orElse(null);

        // Enumeration protection: return identical generic message whether account exists or not
        if (account == null || account.getStatus() != AccountStatus.ACTIVE) {
            return new com.doan1.identity.dto.response.ForgotPasswordResponse(
                    "Nếu tài khoản tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được xử lý.", null);
        }

        String rawToken = UUID.randomUUID().toString().replace("-", "");
        String tokenHash = hashToken(rawToken);
        java.time.Instant expiresAt = java.time.Instant.now().plus(java.time.Duration.ofHours(1));

        resetTokens.save(new com.doan1.identity.entity.PasswordResetToken(account.getId(), tokenHash, expiresAt));
        return new com.doan1.identity.dto.response.ForgotPasswordResponse(
                "Nếu tài khoản tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được xử lý.", rawToken);
    }

    @Override
    @Transactional
    public void resetPassword(com.doan1.identity.dto.request.ResetPasswordRequest request) {
        String tokenHash = hashToken(request.token().trim());
        com.doan1.identity.entity.PasswordResetToken resetToken = resetTokens.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn."));

        if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
        }

        Account account = accounts.findById(resetToken.getAccountId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tài khoản không tồn tại."));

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
        return new LoginResponse(tokens.issue(account), tokens.ttlSeconds(),
                refresh.value(), refresh.expiresIn(), AccountMapper.toResponse(account));
    }

    private static String normalizePhone(String phoneNumber) {
        return phoneNumber.replaceAll("[\\s()-]", "");
    }
}
