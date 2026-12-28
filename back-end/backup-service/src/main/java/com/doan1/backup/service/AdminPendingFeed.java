package com.doan1.backup.service;

import com.doan1.api.AdminPendingCounts;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AdminPendingFeed {
  private final URI endpoint;
  private final ObjectMapper json;

  public AdminPendingFeed(
      @Value("${NOTIFICATION_SERVICE_URL:http://localhost:8087}") String baseUrl,
      ObjectMapper json) {
    this.endpoint = URI.create(baseUrl + "/internal/admin/pending-counts");
    this.json = json;
  }

  // One authenticated stream per Admin session. Retry the stream independently of backup logs.
  public void listen(String bearer, Consumer<AdminPendingCounts> publish, Runnable unavailable) {
    int delay = 1;
    while (!Thread.currentThread().isInterrupted()) {
      try {
        var connection = (HttpURLConnection) endpoint.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(45000);
        connection.setRequestProperty("Authorization", bearer);
        connection.setRequestProperty("Accept", "application/x-ndjson");
        try (var input =
            new BufferedReader(
                new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
          String line;
          while ((line = input.readLine()) != null) {
            if (line.isBlank()) continue;
            var counts = json.readValue(line, AdminPendingCounts.class);
            if (counts == null) throw new IOException("Missing Admin counts");
            publish.accept(counts);
            delay = 1;
          }
        } finally {
          connection.disconnect();
        }
      } catch (IOException | RuntimeException failure) {
        // A missing or malformed response must not replace the last good counts with zeroes.
      }
      if (Thread.currentThread().isInterrupted()) return;
      unavailable.run();
      try {
        Thread.sleep(delay * 1000L);
        delay = Math.min(30, delay * 2);
      } catch (InterruptedException closed) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
