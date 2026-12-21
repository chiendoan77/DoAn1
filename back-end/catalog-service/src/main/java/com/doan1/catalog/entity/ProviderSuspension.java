package com.doan1.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "provider_suspensions")
public class ProviderSuspension {
  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "provider_id")
  private UUID providerId;

  @Column(nullable = false)
  private boolean suspended;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ProviderSuspension() {}

  public ProviderSuspension(UUID providerId, boolean suspended, Instant updatedAt) {
    this.providerId = providerId;
    this.suspended = suspended;
    this.updatedAt = updatedAt;
  }

  public UUID getProviderId() {
    return providerId;
  }

  public boolean isSuspended() {
    return suspended;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void change(boolean suspended, Instant updatedAt) {
    this.suspended = suspended;
    this.updatedAt = updatedAt;
  }
}
