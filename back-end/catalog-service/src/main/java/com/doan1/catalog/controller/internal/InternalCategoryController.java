package com.doan1.catalog.controller.internal;

import com.doan1.catalog.dto.response.InternalCategoryResponse;
import com.doan1.catalog.service.CategoryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/internal/categories")
public class InternalCategoryController {
    private final CategoryService categories;
    private final String serviceApiKey;

    public InternalCategoryController(
            CategoryService categories,
            @Value("${service.api-keys.profile:}") String serviceApiKey) {
        this.categories = categories;
        this.serviceApiKey = serviceApiKey;
    }

    @GetMapping("/{id}")
    public InternalCategoryResponse get(
            @PathVariable String id,
            @RequestHeader(name = "X-Service-Api-Key", required = false) String suppliedKey) {
        if (serviceApiKey.length() < 32) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Internal API key is not configured.");
        }
        if (suppliedKey == null || !MessageDigest.isEqual(
                serviceApiKey.getBytes(StandardCharsets.UTF_8), suppliedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid service API key is required.");
        }
        return categories.internalGet(id);
    }
}
