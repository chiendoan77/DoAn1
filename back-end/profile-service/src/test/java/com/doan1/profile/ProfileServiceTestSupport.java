package com.doan1.profile;

import static org.mockito.Mockito.reset;

import com.doan1.profile.client.CatalogCategoryClient;
import com.doan1.profile.client.IdentityAccountClient;
import com.doan1.profile.repository.CustomerProfileRepository;
import com.doan1.profile.repository.ProfileOutboxEventRepository;
import com.doan1.profile.repository.ProviderProfileRepository;
import com.doan1.profile.service.ProfileImageStorage;
import com.doan1.security.test.JwtTestKeys;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:profile;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.flyway.enabled=false",
      "spring.rabbitmq.listener.simple.auto-startup=false",
      "app.outbox.enabled=false",
      "service.api-keys.booking=booking-internal-key-for-profile-tests",
      "service.api-keys.catalog=catalog-internal-key-for-profile-tests",
      "services.catalog.api-key=profile-catalog-internal-key-for-profile-tests",
      "service.api-keys.review=review-internal-key-for-profile-tests"
    })
@AutoConfigureMockMvc
abstract class ProfileServiceTestSupport {
  @DynamicPropertySource
  static void jwtKeys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @Autowired protected MockMvc mockMvc;
  @Autowired protected ProviderProfileRepository providers;
  @Autowired protected CustomerProfileRepository customers;
  @Autowired protected com.doan1.profile.repository.AdminAuditLogRepository auditLogs;
  @Autowired protected ProfileOutboxEventRepository outboxEvents;
  @MockBean protected IdentityAccountClient identity;
  @MockBean protected CatalogCategoryClient catalogCategories;
  @MockBean protected ProfileImageStorage imageStorage;

  @BeforeEach
  void clearProfiles() {
    reset(imageStorage);
    providers.deleteAll();
    customers.deleteAll();
    auditLogs.deleteAll();
    outboxEvents.deleteAll();
    org.mockito.Mockito.when(
            catalogCategories.requireActiveCategory(org.mockito.ArgumentMatchers.anyString()))
        .thenAnswer(
            invocation ->
                new CatalogCategoryClient.CategoryDetails(
                    invocation.getArgument(0), invocation.getArgument(0), true));
  }

  protected static String token(UUID id, String role) {
    return JwtTestKeys.token(id, role, "Provider");
  }
}
