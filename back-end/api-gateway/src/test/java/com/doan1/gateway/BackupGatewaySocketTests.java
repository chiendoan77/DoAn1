package com.doan1.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.doan1.security.test.JwtTestKeys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "management.server.port=0")
class BackupGatewaySocketTests {
  private static final String PATH = "/api/admin/backups/ws";
  private static final String TOKEN = JwtTestKeys.token(UUID.randomUUID(), "ADMIN", "Admin");
  private static final String SNAPSHOT = "x".repeat(150_000);
  private static final DisposableServer upstream =
      HttpServer.create()
          .port(0)
          .handle(
              (request, response) -> {
                var headers = request.requestHeaders();
                if (!PATH.equals(request.uri())
                    || !("Bearer " + TOKEN).equals(headers.get("Authorization"))
                    || headers.contains("Cookie")
                    || !"https://localhost".equals(headers.get("Origin"))) {
                  return response.status(403).send();
                }
                return response.sendWebsocket(
                    (in, out) -> out.sendString(Mono.just(SNAPSHOT)).then());
              })
          .bindNow();

  @DynamicPropertySource
  static void configure(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
    registry.add("services.backup.url", () -> "http://localhost:" + upstream.port());
  }

  @AfterAll
  static void shutdown() {
    upstream.disposeNow();
  }

  @Test
  void upgradesBackupRouteAndForwardsLargeSnapshot(@LocalServerPort int port) throws Exception {
    var result = new CompletableFuture<String>();
    var listener =
        new WebSocket.Listener() {
          private final StringBuilder text = new StringBuilder();

          @Override
          public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            text.append(data);
            if (last) result.complete(text.toString());
            socket.request(1);
            return null;
          }
        };
    var socket =
        HttpClient.newHttpClient()
            .newWebSocketBuilder()
            .header("Cookie", "nhatot_session=" + TOKEN + "; nhatot_refresh=private")
            .header("Origin", "https://localhost")
            .buildAsync(URI.create("ws://localhost:" + port + PATH), listener)
            .get(10, TimeUnit.SECONDS);
    try {
      assertEquals(SNAPSHOT, result.get(5, TimeUnit.SECONDS));
    } finally {
      socket.abort();
    }
  }
}
