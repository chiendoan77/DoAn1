package com.doan1.profile.client;

import com.doan1.api.PageResponse;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ReviewVisibilityClient {
  private static final ParameterizedTypeReference<PageResponse<ReviewVisibilityItem>> PAGE_TYPE =
      new ParameterizedTypeReference<>() {};

  private final RestClient client;
  private final String apiKey;

  public ReviewVisibilityClient(
      RestClient.Builder builder,
      @Value("${services.review.url:http://localhost:8088}") String reviewUrl,
      @Value("${services.review.api-key:}") String apiKey) {
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(Duration.ofSeconds(5));
    this.client = builder.baseUrl(reviewUrl).requestFactory(requestFactory).build();
    this.apiKey = apiKey;
  }

  public PageResponse<ReviewVisibilityItem> providerVisibility(int page, int size) {
    if (apiKey == null || apiKey.length() < 32) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Thiếu API key nội bộ tới Review.");
    }
    try {
      PageResponse<ReviewVisibilityItem> body =
          client
              .get()
              .uri(
                  uriBuilder ->
                      uriBuilder
                          .path("/internal/reviews/provider-visibility")
                          .queryParam("page", page)
                          .queryParam("size", size)
                          .build())
              .header("X-Service-Api-Key", apiKey)
              .retrieve()
              .body(PAGE_TYPE);
      if (body == null) {
        throw new ResponseStatusException(
            HttpStatus.BAD_GATEWAY, "Review trả về dữ liệu đánh giá không hợp lệ.");
      }
      return body;
    } catch (RestClientException exception) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Không thể lấy dữ liệu đánh giá từ Review.");
    }
  }

  public record ReviewVisibilityItem(UUID reviewId, UUID targetId, int rating, boolean hidden) {}
}
