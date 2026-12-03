package com.doan1.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

@Entity
@Table(name = "booking_creation_locks", uniqueConstraints = @UniqueConstraint(
        name = "uk_booking_creation_lock_scope",
        columnNames = {"scope_type", "scope_id", "scope_key"}))
public class BookingCreationLock {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 24)
    private BookingLockScope scopeType;

    @Column(name = "scope_id", nullable = false)
    private UUID scopeId;

    @Column(name = "scope_key", nullable = false, length = 40)
    private String scopeKey;

    protected BookingCreationLock() {
    }

    public BookingCreationLock(BookingLockScope scopeType, UUID scopeId, String scopeKey) {
        this.scopeType = scopeType;
        this.scopeId = scopeId;
        this.scopeKey = scopeKey;
    }
}
