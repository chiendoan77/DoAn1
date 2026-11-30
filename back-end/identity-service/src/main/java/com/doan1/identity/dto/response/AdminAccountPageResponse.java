package com.doan1.identity.dto.response;

import java.util.List;

public record AdminAccountPageResponse(
        List<AdminAccountResponse> content,
        long totalElements,
        int totalPages,
        int size,
        int number) {
}
