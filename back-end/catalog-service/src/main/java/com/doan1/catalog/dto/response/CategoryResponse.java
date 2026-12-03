package com.doan1.catalog.dto.response;

public record CategoryResponse(
        String id, String name, String description, String icon, int displayOrder, boolean active) {
}
