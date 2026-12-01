package com.doan1.notification.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
public class IdentityAccountClient {
    private final RestClient client;
    private final String serviceApiKey;

    public IdentityAccountClient(
            RestClient.Builder builder,
            @Value("${services.identity.url:http://localhost:8081}") String identityUrl,
            @Value("${service.api-keys.identity:}") String serviceApiKey) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.baseUrl(identityUrl).requestFactory(requestFactory).build();
        this.serviceApiKey = serviceApiKey;
    }

    public String getEmail(UUID accountId) {
        if (serviceApiKey.length() < 32) {
            throw new IllegalStateException("Notification service API key for Identity is not configured.");
        }
        try {
            InternalAccountEmailResponse response = client.get()
                    .uri("/internal/accounts/{accountId}/email", accountId)
                    .header("X-Service-Api-Key", serviceApiKey)
                    .retrieve()
                    .body(InternalAccountEmailResponse.class);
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
