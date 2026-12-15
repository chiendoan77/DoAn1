package com.doan1.gateway;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.doan1.security.test.JwtTestKeys;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"management.server.port=0"})
@AutoConfigureWebTestClient
class ApiGatewayApplicationTests {
  @DynamicPropertySource
  static void jwtKeys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @Autowired private WebTestClient webTestClient;

  @Autowired private RouteLocator routeLocator;

  @LocalServerPort private int port;

  @Test
  void contextLoads() {}

  @Test
  void rejectsProtectedRequestsWithoutJwt() {
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/api/me")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void protectsCustomerProfileWithoutJwt() {
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/api/customer/profile")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void rejectsMalformedJwtBeforeRouting() {
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/api/admin/packages/pending")
        .header("Authorization", "Bearer invalid")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void doesNotExposePrometheusActuatorOnGatewayPort() {
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/actuator/prometheus")
        .exchange()
        .expectStatus()
        .isNotFound();
  }

  @Test
  void doesNotExposeActuatorInfoOnGatewayPort() {
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/actuator/info")
        .exchange()
        .expectStatus()
        .isNotFound();
  }

  @Test
  void rejectsAdminRouteForCustomerRole() {
    String token = JwtTestKeys.token(UUID.randomUUID(), "CUSTOMER", "Customer");
    webTestClient
        .get()
        .uri("http://localhost:" + port + "/api/admin/packages/pending")
        .header("Authorization", "Bearer " + token)
        .exchange()
        .expectStatus()
        .isForbidden();
  }

  @Test
  void catalogGatewayRouteMatchesAdminPackagesAndCategories() {
    var routes = routeLocator.getRoutes().collectList().block();
    org.junit.jupiter.api.Assertions.assertNotNull(routes);

    Route catalogRoute =
        routes.stream()
            .filter(route -> route.getId().equals("catalog-categories"))
            .findFirst()
            .orElseThrow();

    assertTrue(
        Mono.from(
                catalogRoute
                    .getPredicate()
                    .apply(
                        MockServerWebExchange.from(
                            MockServerHttpRequest.get("/api/admin/packages/pending").build())))
            .block());
    assertTrue(
        Mono.from(
                catalogRoute
                    .getPredicate()
                    .apply(
                        MockServerWebExchange.from(
                            MockServerHttpRequest.get("/api/admin/categories").build())))
            .block());
  }

  @Test
  void backupGatewayRouteMatchesAdminBackupEndpoints() {
    var routes = routeLocator.getRoutes().collectList().block();
    org.junit.jupiter.api.Assertions.assertNotNull(routes);

    Route backupRoute =
        routes.stream().filter(route -> route.getId().equals("backup")).findFirst().orElseThrow();

    assertTrue(
        Mono.from(
                backupRoute
                    .getPredicate()
                    .apply(
                        MockServerWebExchange.from(
                            MockServerHttpRequest.get("/api/admin/backups").build())))
            .block());
    assertTrue(
        Mono.from(
                backupRoute
                    .getPredicate()
                    .apply(
                        MockServerWebExchange.from(
                            MockServerHttpRequest.post("/api/admin/backups/restore").build())))
            .block());
  }

  @Test
  void rateLimitsRepeatedAuthRequests() {
    for (int i = 0; i < 10; i++) {
      webTestClient.post().uri("http://localhost:" + port + "/api/auth/login").exchange();
    }
    webTestClient
        .post()
        .uri("http://localhost:" + port + "/api/auth/login")
        .exchange()
        .expectStatus()
        .isEqualTo(429);
  }
}
