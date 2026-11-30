package com.doan1.identity.dto.response;

import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.enums.Role;

import java.time.Instant;
import java.util.UUID;

public record AdminAccountResponse(
        UUID id,
        String email,
        String phoneNumber,
        String username,
        String fullName,
        Role role,
        AccountStatus status,
        Instant createdAt) {
}
