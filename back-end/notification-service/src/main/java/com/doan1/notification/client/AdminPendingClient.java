package com.doan1.notification.client;

import com.doan1.api.AdminPendingCounts;
import com.doan1.notification.port.AdminPendingSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AdminPendingClient implements AdminPendingSource {
  private record ProfileCounts(Long providers, Long categories) {}

  private final RestClient http;
  private final String profile;
  private final String catalog;
  private final String booking;

  public AdminPendingClient(
      RestClient.Builder builder,
      @Value("${PROFILE_SERVICE_URL:http://localhost:8085}") String profile,
      @Value("${CATALOG_SERVICE_URL:http://localhost:8086}") String catalog,
      @Value("${BOOKING_SERVICE_URL:http://localhost:8083}") String booking) {
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(2000);
    factory.setReadTimeout(3000);
    this.http = builder.requestFactory(factory).build();
    this.profile = profile + "/api/admin/providers/pending-counts";
    this.catalog = catalog + "/api/admin/packages/pending-count";
    this.booking = booking + "/api/admin/bookings/pending-count";
  }

  @Override
  public AdminPendingCounts snapshot(String authorization) {
    var profiles = get(profile, authorization, ProfileCounts.class);
    return new AdminPendingCounts(
        profiles.providers(),
        profiles.categories(),
        get(catalog, authorization, Long.class),
        get(booking, authorization, Long.class));
  }

  private <T> T get(String url, String authorization, Class<T> type) {
    T result =
        http.get().uri(url).header(HttpHeaders.AUTHORIZATION, authorization).retrieve().body(type);
    if (result == null) throw new IllegalStateException("Missing Admin count");
    return result;
  }
}
