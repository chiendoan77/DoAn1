package com.doan1.booking;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.doan1.booking.client.CatalogClient;
import com.doan1.booking.client.ProfileClient;
import com.doan1.booking.repository.BookingOutboxEventRepository;
import com.doan1.booking.repository.BookingRepository;
import com.doan1.security.test.JwtTestKeys;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:booking;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.datasource.username=sa",
      "spring.datasource.password=sa",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.flyway.enabled=false",
      "app.outbox.enabled=false",
      "service.api-keys.profile=test-booking-profile-key",
      "service.api-keys.review=internal-review-booking-api-key-for-tests"
    })
@AutoConfigureMockMvc
abstract class BookingServiceTestSupport {
  protected static final String REVIEW_BOOKING_API_KEY =
      "internal-review-booking-api-key-for-tests";

  @DynamicPropertySource
  static void jwtKeys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @Autowired protected MockMvc mockMvc;

  @Autowired protected BookingRepository bookings;

  @Autowired protected BookingOutboxEventRepository outboxEvents;

  @MockBean protected ProfileClient profiles;

  @MockBean protected CatalogClient catalog;

  @BeforeEach
  void resetState() {
    bookings.deleteAll();
    outboxEvents.deleteAll();
    when(catalog.getCategoryName(anyString()))
        .thenAnswer(
            invocation -> {
              org.junit.jupiter.api.Assertions.assertFalse(
                  org.springframework.transaction.support.TransactionSynchronizationManager
                      .isActualTransactionActive(),
                  "Catalog lookup must precede booking locks");
              return invocation.getArgument(0);
            });
  }

  protected int createBookingStatus(UUID customerId, UUID packageId, OffsetDateTime scheduledAt) {
    try {
      return mockMvc
          .perform(
              post("/api/bookings")
                  .header("Authorization", "Bearer " + token(customerId, "CUSTOMER"))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                                    {"packageId":"%s","scheduledAt":"%s","address":"Hà Nội","description":"Dọn nhà"}
                                    """
                          .formatted(packageId, scheduledAt)))
          .andReturn()
          .getResponse()
          .getStatus();
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  protected static String token(UUID id, String role) {
    return JwtTestKeys.token(id, role, "Test User");
  }
}
