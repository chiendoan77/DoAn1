package com.doan1.identity.dto.response;

import com.doan1.identity.enums.AccountStatus;

public record InternalAccountStatusResponse(AccountStatus status, String role) {}
