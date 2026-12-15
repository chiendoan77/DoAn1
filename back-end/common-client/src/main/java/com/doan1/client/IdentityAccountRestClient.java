package com.doan1.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public class IdentityAccountRestClient {
    private final RestClient client;
    private final String apiKey;

    public IdentityAccountRestClient(RestClient.Builder builder, String identityUrl, String apiKey) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.baseUrl(identityUrl).requestFactory(requestFactory).build();
        this.apiKey = apiKey;
    }

    public boolean hasConfiguredApiKey() {
        return apiKey.length() >= 32;
    }

    public <T> T getAccountResource(UUID accountId, String resource, Class<T> responseType) {
        return client.get()
                .uri("/internal/accounts/{accountId}/{resource}", accountId, resource)
                .header("X-Service-Api-Key", apiKey)
                .retrieve()
                .body(responseType);
    }
}
