package com.doan1.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventContractTests {
  private final JsonMapper objectMapper =
      JsonMapper.builder()
          .addModule(new JavaTimeModule())
          .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
          .build();

  @Test
  void providerDecisionUsesExistingFieldsAndRoundTrips() throws Exception {
    ProviderDecisionEvent event =
        new ProviderDecisionEvent(id(1), "ProviderApproved", id(2), id(3), null, "category-1");

    assertContract(
        event,
        ProviderDecisionEvent.class,
        List.of(
            "eventId",
            "eventType",
            "providerProfileId",
            "identityAccountId",
            "reason",
            "categoryId"));
  }

  @Test
  void bookingCompletedUsesExistingFieldsAndRoundTrips() throws Exception {
    BookingCompletedEvent event =
        new BookingCompletedEvent(
            id(1), "BookingCompleted", id(2), id(3), id(4), "Customer", "Provider", "Cleaning");

    assertContract(
        event,
        BookingCompletedEvent.class,
        List.of(
            "eventId",
            "eventType",
            "bookingId",
            "customerAccountId",
            "providerAccountId",
            "customerName",
            "providerName",
            "packageName"));
  }

  @Test
  void bookingCancelledUsesExistingFieldsAndRoundTrips() throws Exception {
    BookingCancelledEvent event =
        new BookingCancelledEvent(
            id(1),
            "BookingCancelled",
            id(2),
            id(3),
            id(4),
            "CUSTOMER",
            null,
            Instant.parse("2026-01-02T03:04:05Z"));

    assertContract(
        event,
        BookingCancelledEvent.class,
        List.of(
            "eventId",
            "eventType",
            "bookingId",
            "customerAccountId",
            "providerAccountId",
            "cancelledByRole",
            "reason",
            "cancelledAt"));
  }

  @Test
  void packageEventDistinguishesProfileAndAccountAndRoundTrips() throws Exception {
    PackageEvent event =
        new PackageEvent(
            id(1),
            "PackageApproved",
            id(2),
            id(3),
            id(4),
            null,
            null,
            Instant.parse("2026-01-02T03:04:05Z"));

    assertContract(
        event,
        PackageEvent.class,
        List.of(
            "eventId",
            "eventType",
            "packageId",
            "providerId",
            "providerAccountId",
            "adminId",
            "reason",
            "occurredAt"));
  }

  @Test
  void reviewSubmittedUsesExistingFieldsAndRoundTrips() throws Exception {
    ReviewSubmittedEvent event =
        new ReviewSubmittedEvent(
            id(1),
            "ReviewSubmitted",
            id(2),
            id(3),
            "PROVIDER",
            5,
            Instant.parse("2026-01-02T03:04:05Z"));

    assertContract(
        event,
        ReviewSubmittedEvent.class,
        List.of(
            "eventId", "eventType", "reviewId", "targetId", "targetRole", "rating", "occurredAt"));
  }

  private <T> void assertContract(T event, Class<T> eventType, List<String> expectedFields)
      throws Exception {
    String json = objectMapper.writeValueAsString(event);
    JsonNode tree = objectMapper.readTree(json);
    List<String> actualFields = new ArrayList<>();
    tree.fieldNames().forEachRemaining(actualFields::add);

    assertEquals(expectedFields, actualFields);
    assertEquals(event, objectMapper.readValue(json, eventType));
  }

  private static UUID id(int value) {
    return new UUID(0, value);
  }
}
