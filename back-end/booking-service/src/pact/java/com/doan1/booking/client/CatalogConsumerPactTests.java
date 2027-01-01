package com.doan1.booking.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import au.com.dius.pact.consumer.MockServer;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.dsl.PactDslWithProvider;
import au.com.dius.pact.consumer.junit5.PactConsumerTest;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.RequestResponsePact;
import au.com.dius.pact.core.model.annotations.Pact;
import au.com.dius.pact.core.model.annotations.PactDirectory;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@PactConsumerTest
@PactDirectory("target/pacts")
@PactTestFor(providerName = "catalog-service", pactVersion = PactSpecVersion.V3)
class CatalogConsumerPactTests {
  private static final String TEST_KEY = "pact-only-booking-catalog-1234567890";
  private static final UUID ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
  private static final UUID PROVIDER = UUID.fromString("22222222-2222-4222-8222-222222222222");

  private CatalogClient client(MockServer server) {
    return new CatalogClient(RestClient.builder(), server.getUrl(), TEST_KEY);
  }

  @Pact(consumer = "booking-service")
  public RequestResponsePact approvedPackage(PactDslWithProvider builder) {
    return builder
        .given("an approved cleaning package")
        .uponReceiving("get an approved package for a booking")
        .method("GET")
        .path("/internal/catalog/packages/" + ID)
        .headers("X-Service-Api-Key", TEST_KEY)
        .willRespondWith()
        .status(200)
        .body(
            new PactDslJsonBody()
                .stringValue("id", ID.toString())
                .stringValue("providerId", PROVIDER.toString())
                .stringValue("categoryId", "cleaning")
                .stringValue("name", "Cleaning package")
                .numberValue("price", 125000)
                .integerType("durationMinutes", 90)
                .stringValue("status", "APPROVED"))
        .toPact();
  }

  @Test
  @PactTestFor(pactMethod = "approvedPackage")
  void readsApprovedPackage(MockServer server) {
    var result = client(server).getApprovedPackage(ID);
    assertEquals(ID, result.id());
    assertEquals(PROVIDER, result.providerId());
    assertEquals("cleaning", result.categoryId());
    assertEquals("Cleaning package", result.name());
    assertEquals(new BigDecimal("125000"), result.price());
    assertEquals(90, result.durationMinutes());
    assertEquals("APPROVED", result.status());
  }

  @Pact(consumer = "booking-service")
  public RequestResponsePact unavailablePackage(PactDslWithProvider builder) {
    return builder
        .given("the package is unavailable")
        .uponReceiving("get a missing package")
        .method("GET")
        .path("/internal/catalog/packages/" + ID)
        .headers("X-Service-Api-Key", TEST_KEY)
        .willRespondWith()
        .status(404)
        .toPact();
  }

  @Test
  @PactTestFor(pactMethod = "unavailablePackage")
  void translatesMissingPackage(MockServer server) {
    var exception =
        assertThrows(ResponseStatusException.class, () -> client(server).getApprovedPackage(ID));
    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
  }

  @Pact(consumer = "booking-service")
  public RequestResponsePact category(PactDslWithProvider builder) {
    return builder
        .given("the cleaning category is active")
        .uponReceiving("get the public cleaning category")
        .method("GET")
        .path("/api/catalog/categories/cleaning")
        .willRespondWith()
        .status(200)
        .body(new PactDslJsonBody().stringValue("id", "cleaning").stringType("name", "Dọn dẹp nhà"))
        .toPact();
  }

  @Test
  @PactTestFor(pactMethod = "category")
  void readsCategory(MockServer server) {
    assertEquals("Dọn dẹp nhà", client(server).getCategoryName("cleaning"));
  }
}
