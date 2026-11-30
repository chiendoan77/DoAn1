package com.doan1.booking.service;

import com.doan1.booking.entity.BookingLockScope;
import com.doan1.booking.repository.BookingCreationLockRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class BookingCreationLockManager {
    private final BookingCreationLockRepository locks;
    private final BookingCreationLockInitializer initializer;

    public BookingCreationLockManager(
            BookingCreationLockRepository locks,
            BookingCreationLockInitializer initializer) {
        this.locks = locks;
        this.initializer = initializer;
    }

    @Transactional
    public void lockCustomerCategory(UUID customerAccountId, String categoryId) {
        lock(BookingLockScope.CUSTOMER_CATEGORY, customerAccountId, categoryId);
    }

    @Transactional
    public void lockProviderSchedule(UUID providerAccountId) {
        lock(BookingLockScope.PROVIDER_SCHEDULE, providerAccountId, "");
    }

    private void lock(BookingLockScope scopeType, UUID scopeId, String scopeKey) {
        if (!locks.existsByScopeTypeAndScopeIdAndScopeKey(scopeType, scopeId, scopeKey)) {
            try {
                initializer.ensureLockRow(scopeType, scopeId, scopeKey);
            } catch (DataIntegrityViolationException concurrentCreate) {
                // Another request inserted this unique scope first; lock its row below.
            }
        }
        locks.lockByScope(scopeType, scopeId, scopeKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Không thể khóa tài nguyên đặt lịch."));
    }
}
