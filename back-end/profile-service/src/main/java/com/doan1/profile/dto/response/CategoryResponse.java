package com.doan1.profile.dto.response;

import com.doan1.profile.enums.ProviderCategoryStatus;

public record CategoryResponse(String id, ProviderCategoryStatus status, String rejectionReason) {
}
