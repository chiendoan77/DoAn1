package com.doan1.booking.repository;

import com.doan1.booking.entity.BookingCreationLock;
import com.doan1.booking.entity.BookingLockScope;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BookingCreationLockRepository extends JpaRepository<BookingCreationLock, UUID> {
    boolean existsByScopeTypeAndScopeIdAndScopeKey(BookingLockScope scopeType, UUID scopeId, String scopeKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT lockRow FROM BookingCreationLock lockRow " +
            "WHERE lockRow.scopeType = :scopeType AND lockRow.scopeId = :scopeId AND lockRow.scopeKey = :scopeKey")
    Optional<BookingCreationLock> lockByScope(
            @Param("scopeType") BookingLockScope scopeType,
            @Param("scopeId") UUID scopeId,
            @Param("scopeKey") String scopeKey);
}
