package com.doan1.profile.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class CatalogCategoryClient {
    private final RestClient client;
    private final String apiKey;

    public CatalogCategoryClient(
            RestClient.Builder builder,
            @Value("${services.catalog.url:http://localhost:8086}") String catalogUrl,
            @Value("${services.catalog.api-key:}") String apiKey) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.baseUrl(catalogUrl).requestFactory(requestFactory).build();
        this.apiKey = apiKey;
    }

    public CategoryDetails requireActiveCategory(String categoryId) {
        if (apiKey.length() < 32) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Thiếu API key nội bộ tới Catalog.");
        }
        try {
            CategoryDetails category = client.get()
                    .uri("/internal/categories/{id}", categoryId)
                    .header("X-Service-Api-Key", apiKey)
                    .retrieve()
                    .body(CategoryDetails.class);
            if (category == null || !categoryId.equals(category.id())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY, "Catalog trả về danh mục không hợp lệ.");
            }
            if (!category.active()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Danh mục dịch vụ hiện không hoạt động.");
            }
            return category;
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Danh mục dịch vụ không tồn tại.");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Không thể xác minh danh mục với Catalog.");
        }
    }

    public record CategoryDetails(String id, String name, boolean active) {
    }
}
