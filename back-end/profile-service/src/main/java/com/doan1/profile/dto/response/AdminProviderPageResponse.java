package com.doan1.profile.dto.response;

import java.util.List;

public record AdminProviderPageResponse(
        List<AdminProviderResponse> content,
        long totalElements,
        int totalPages,
        int size,
        int number) {
}
