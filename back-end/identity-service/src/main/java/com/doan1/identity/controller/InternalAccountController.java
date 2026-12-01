package com.doan1.identity.controller;

import com.doan1.identity.dto.response.InternalAccountStatusResponse;
import com.doan1.identity.dto.response.InternalAccountEmailResponse;
import com.doan1.identity.entity.Account;
import com.doan1.identity.enums.AccountStatus;
import com.doan1.identity.repository.AccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

@RestController
public class InternalAccountController {
    private final AccountRepository accounts;
    private final byte[] profileApiKey;
    private final byte[] notificationApiKey;

    public InternalAccountController(AccountRepository accounts,
            @Value("${service.api-keys.profile:}") String profileApiKey,
            @Value("${service.api-keys.notification:}") String notificationApiKey) {
        this.accounts = accounts;
        this.profileApiKey = profileApiKey.getBytes(StandardCharsets.UTF_8);
        this.notificationApiKey = notificationApiKey.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/internal/accounts/{accountId}/status")
    public InternalAccountStatusResponse getStatus(HttpServletRequest request, @PathVariable UUID accountId) {
        requireValidApiKey(request.getHeader("X-Service-Api-Key"), profileApiKey);
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        AccountStatus status = account.getStatus();
        return new InternalAccountStatusResponse(status);
    }

    @GetMapping("/internal/accounts/{accountId}/email")
    public InternalAccountEmailResponse getEmail(HttpServletRequest request, @PathVariable UUID accountId) {
        requireValidApiKey(request.getHeader("X-Service-Api-Key"), notificationApiKey);
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        return new InternalAccountEmailResponse(account.getEmail());
    }

    private static void requireValidApiKey(String provided, byte[] expectedApiKey) {
        if (expectedApiKey.length < 32) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Internal API key is not configured.");
        }
        if (provided == null
                || !MessageDigest.isEqual(expectedApiKey, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal API key.");
        }
    }
}
