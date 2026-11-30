package com.doan1.booking.service;

import com.doan1.booking.entity.BookingCreationLock;
import com.doan1.booking.entity.BookingLockScope;
import com.doan1.booking.repository.BookingCreationLockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class BookingCreationLockInitializer {
    private final BookingCreationLockRepository locks;

    public BookingCreationLockInitializer(BookingCreationLockRepository locks) {
        this.locks = locks;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureLockRow(BookingLockScope scopeType, UUID scopeId, String scopeKey) {
        locks.saveAndFlush(new BookingCreationLock(scopeType, scopeId, scopeKey));
    }
}
