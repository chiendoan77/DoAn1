package com.doan1.identity.entity;

import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {
  @Id private UUID id;

  @Column(nullable = false, unique = true, length = 320)
  private String email;

  @Column(name = "phone_number", nullable = false, unique = true, length = 24)
  private String phoneNumber;

  @Column(nullable = false, unique = true, length = 40)
  private String username;

  @Column(name = "full_name", nullable = false, length = 120)
  private String fullName;

  @Column(name = "password_hash", nullable = false, length = 100)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Role role;

  @Enumerated(EnumType.STRING)
  @Column(
      name = "status",
      nullable = false,
      length = 16,
      columnDefinition = "varchar(16) default 'ACTIVE'")
  private AccountStatus status = AccountStatus.ACTIVE;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "failed_login_attempts", nullable = false)
  private int failedLoginAttempts = 0;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified = true;

  @Column(name = "email_verification_code_hash", length = 60)
  private String emailVerificationCodeHash;

  @Column(name = "email_verification_expires_at")
  private Instant emailVerificationExpiresAt;

  @Column(name = "email_verification_sent_at")
  private Instant emailVerificationSentAt;

  @Column(name = "email_verification_attempts", nullable = false)
  private int emailVerificationAttempts;

  protected Account() {}

  public Account(
      String email,
      String phoneNumber,
      String username,
      String fullName,
      String passwordHash,
      Role role) {
    this(email, phoneNumber, username, fullName, passwordHash, role, true);
  }

  public Account(
      String email,
      String phoneNumber,
      String username,
      String fullName,
      String passwordHash,
      Role role,
      boolean emailVerified) {
    this.id = UUID.randomUUID();
    this.email = email;
    this.phoneNumber = phoneNumber;
    this.username = username;
    this.fullName = fullName;
    this.passwordHash = passwordHash;
    this.role = role;
    this.createdAt = Instant.now();
    this.emailVerified = emailVerified;
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getPhoneNumber() {
    return phoneNumber;
  }

  public String getUsername() {
    return username;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public Role getRole() {
    return role;
  }

  public AccountStatus getStatus() {
    return status;
  }

  public void setStatus(AccountStatus status) {
    this.status = status;
  }

  public void setPasswordHash(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public int getFailedLoginAttempts() {
    return failedLoginAttempts;
  }

  /**
   * Ghi nhận một lần đăng nhập sai. Nếu lần khóa trước đã hết hạn thì bộ đếm được tính lại từ đầu,
   * nhờ vậy một lần gõ sai sau khi hết khóa không kích hoạt khóa mới ngay lập tức.
   */
  public void registerFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
    if (lockedUntil != null && !now.isBefore(lockedUntil)) {
      failedLoginAttempts = 0;
      lockedUntil = null;
    }
    failedLoginAttempts++;
    if (failedLoginAttempts >= maxAttempts) {
      lockedUntil = now.plus(lockDuration);
    }
  }

  public void resetFailedLoginAttempts() {
    this.failedLoginAttempts = 0;
    this.lockedUntil = null;
  }

  public Instant getLockedUntil() {
    return lockedUntil;
  }

  public void setLockedUntil(Instant lockedUntil) {
    this.lockedUntil = lockedUntil;
  }

  public boolean isTemporarilyLocked() {
    return lockedUntil != null && Instant.now().isBefore(lockedUntil);
  }

  public boolean isEmailVerified() {
    return emailVerified;
  }

  public String getEmailVerificationCodeHash() {
    return emailVerificationCodeHash;
  }

  public Instant getEmailVerificationExpiresAt() {
    return emailVerificationExpiresAt;
  }

  public Instant getEmailVerificationSentAt() {
    return emailVerificationSentAt;
  }

  public int getEmailVerificationAttempts() {
    return emailVerificationAttempts;
  }

  public void issueEmailVerificationCode(String codeHash, Instant expiresAt, Instant sentAt) {
    this.emailVerificationCodeHash = codeHash;
    this.emailVerificationExpiresAt = expiresAt;
    this.emailVerificationSentAt = sentAt;
    this.emailVerificationAttempts = 0;
  }

  public void incrementEmailVerificationAttempts() {
    emailVerificationAttempts++;
  }

  public void clearEmailVerificationCode() {
    emailVerificationCodeHash = null;
    emailVerificationExpiresAt = null;
    emailVerificationAttempts = 0;
  }

  public void markEmailVerified() {
    emailVerified = true;
    clearEmailVerificationCode();
    emailVerificationSentAt = null;
  }
}
