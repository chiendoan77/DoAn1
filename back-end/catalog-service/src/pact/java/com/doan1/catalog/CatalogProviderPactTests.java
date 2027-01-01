package com.doan1.catalog;

import au.com.dius.pact.provider.junit5.HttpTestTarget;
import au.com.dius.pact.provider.junit5.PactVerificationContext;
import au.com.dius.pact.provider.junit5.PactVerificationInvocationContextProvider;
import au.com.dius.pact.provider.junitsupport.Provider;
import au.com.dius.pact.provider.junitsupport.State;
import au.com.dius.pact.provider.junitsupport.loader.PactFolder;
import com.doan1.security.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@Provider("catalog-service")
@PactFolder("../booking-service/target/pacts")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "server.address=127.0.0.1",
      "spring.datasource.url=jdbc:h2:mem:pact_catalog;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "service.api-keys.booking=pact-only-booking-catalog-1234567890",
      "spring.rabbitmq.listener.simple.auto-startup=false",
      "app.outbox.enabled=false",
      "management.tracing.enabled=false"
    })
class CatalogProviderPactTests {
  private static final String ID = "11111111-1111-4111-8111-111111111111";

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;

  @DynamicPropertySource
  static void jwtKeys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @BeforeEach
  void target(PactVerificationContext context) {
    context.setTarget(new HttpTestTarget("127.0.0.1", port));
  }

  @State("the package is unavailable")
  void unavailablePackage() {
    jdbc.update("DELETE FROM service_packages WHERE id = ?", ID);
  }

  @State("the cleaning category is active")
  void activeCategory() {
    jdbc.update("UPDATE categories SET active = TRUE WHERE id = 'cleaning'");
  }

  @State("an approved cleaning package")
  void approvedPackage() {
    unavailablePackage();
    activeCategory();
    jdbc.update(
        """
        INSERT INTO service_packages
          (id, provider_id, owner_account_id, category_id, name, description, price,
           duration_minutes, provider_phone, status, created_at, updated_at)
        VALUES (?, '22222222-2222-4222-8222-222222222222', '33333333-3333-4333-8333-333333333333',
                'cleaning', 'Cleaning package', 'Pact', 125000, 90, '0900000000', 'APPROVED',
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """,
        ID);
  }

  @TestTemplate
  @ExtendWith(PactVerificationInvocationContextProvider.class)
  void verifyContract(PactVerificationContext context) {
    context.verifyInteraction();
  }
}
