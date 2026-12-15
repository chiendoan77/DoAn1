package com.doan1.notification.client;

import com.doan1.client.IdentityAccountRestClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class IdentityAccountClient {
    private final IdentityAccountRestClient identity;

    public IdentityAccountClient(
            RestClient.Builder builder,
            @Value("${services.identity.url:http://localhost:8081}") String identityUrl,
            @Value("${service.api-keys.identity:}") String serviceApiKey) {
        this.identity = new IdentityAccountRestClient(builder, identityUrl, serviceApiKey);
    }

    public String getEmail(UUID accountId) {
        if (!identity.hasConfiguredApiKey()) {
            throw new IllegalStateException("Notification service API key for Identity is not configured.");
        }
        try {
            InternalAccountEmailResponse response = identity.getAccountResource(
                    accountId, "email", InternalAccountEmailResponse.class);
            if (response == null || response.email() == null || response.email().isBlank()) {
                throw new IllegalStateException("Identity returned an invalid account email.");
            }
            return response.email();
        } catch (RestClientException exception) {
            throw new IllegalStateException("Could not retrieve recipient email from Identity.", exception);
        }
    }

    private record InternalAccountEmailResponse(String email) {
    }
}
