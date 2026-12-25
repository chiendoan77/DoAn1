package com.doan1.profile.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Ghi lại mọi thao tác quản trị trên hồ sơ nhà cung cấp (duyệt, từ chối, tạm ngưng). Đây là bản ghi
 * bất biến — không có setter ngoài constructor.
 */
@Entity
@Table(name = "admin_audit_logs")
public class AdminAuditLog {

  @Id private UUID id;

  @Column(name = "admin_id", nullable = false)
  private UUID adminId;

  /** Ví dụ: PROVIDER_APPROVED, PROVIDER_REJECTED, PROVIDER_SUSPENDED */
  @Column(nullable = false, length = 64)
  private String action;

  /** Ví dụ: PROVIDER_PROFILE */
  @Column(name = "target_type", nullable = false, length = 64)
  private String targetType;

  @Column(name = "target_id", nullable = false, length = 36)
  private String targetId;

  @Column(length = 1000)
  private String detail;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected AdminAuditLog() {}

  public AdminAuditLog(
      UUID adminId,
      String action,
      String targetType,
      String targetId,
      String detail,
      Instant createdAt) {
    this.id = UUID.randomUUID();
    this.adminId = adminId;
    this.action = action;
    this.targetType = targetType;
    this.targetId = targetId;
    this.detail = detail;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAdminId() {
    return adminId;
  }

  public String getAction() {
    return action;
  }

  public String getTargetType() {
    return targetType;
  }

  public String getTargetId() {
    return targetId;
  }

  public String getDetail() {
    return detail;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
