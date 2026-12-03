package com.doan1.catalog.dto.response;

import java.time.Instant;
import java.util.UUID;

public record CategoryHistoryResponse(
        UUID id, String categoryId, UUID adminId, String action, String reason, Instant createdAt) {
}
