package com.doan1.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.doan1.api.AdminPendingCounts;
import com.doan1.events.ProviderDecisionEvent;
import com.doan1.notification.channel.NotificationChannel;
import com.doan1.notification.event.ProviderEventConsumer;
import com.doan1.notification.port.AdminPendingSource;
import com.doan1.notification.repository.NotificationRepository;
import com.doan1.security.test.JwtTestKeys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.datasource.url=jdbc:h2:mem:notification-persistence;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.rabbitmq.listener.simple.auto-startup=false",
      "notification.channels.email.enabled=false"
    })
class NotificationPersistenceTests {
  @LocalServerPort int port;
  @MockitoBean AdminPendingSource source;

  private HttpRequest request(String bearer) {
    return HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + "/internal/admin/pending-counts"))
        .timeout(java.time.Duration.ofSeconds(5))
        .header("Authorization", bearer)
        .build();
  }

  @Test
  @org.junit.jupiter.api.Timeout(15)
  void onlyAdminGetsSnapshotAndFreshTotalsAfterEvents(
      @Autowired com.fasterxml.jackson.databind.ObjectMapper json) throws Exception {
    String customer = "Bearer " + JwtTestKeys.token(UUID.randomUUID(), "CUSTOMER", "Test");
    String admin = "Bearer " + JwtTestKeys.token(UUID.randomUUID(), "ADMIN", "Test");
    try (var http = HttpClient.newHttpClient()) {
      assertEquals(
          403, http.send(request(customer), HttpResponse.BodyHandlers.discarding()).statusCode());
      verifyNoInteractions(source);
      var initial = new AdminPendingCounts(2L, 3L, 4L, 5L);
      var next = new AdminPendingCounts(3L, 3L, 4L, 5L);
      when(source.snapshot(admin)).thenReturn(initial, next);
      var response = http.send(request(admin), HttpResponse.BodyHandlers.ofLines());
      assertEquals(200, response.statusCode());
      try (var lines = response.body()) {
        var updates = lines.filter(line -> !line.isBlank()).iterator();
        assertEquals(initial, json.readValue(updates.next(), AdminPendingCounts.class));
        var submitted =
            new ProviderDecisionEvent(
                UUID.randomUUID(),
                "ProviderSubmitted",
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                null);
        consumer.receive(submitted);
        consumer.receive(submitted);
        assertEquals(next, json.readValue(updates.next(), AdminPendingCounts.class));
        verify(source, times(2)).snapshot(admin);
      }
    }
  }

  @Test
  void repeatedBookingGoesToTheSharedAdminInboxOnlyOnce(
      @Autowired com.doan1.notification.event.BookingAdminReviewConsumer reviews,
      @Autowired com.doan1.notification.service.NotificationService service) {
    UUID bookingId = UUID.randomUUID();
    var signal = mock(Runnable.class);
    var unsubscribe = service.subscribeAdminWork(signal);
    var pending =
        new com.doan1.events.BookingAdminReviewEvent(
            UUID.randomUUID(),
            "BookingPendingAdminReview",
            bookingId,
            "PENDING_ADMIN_REVIEW",
            java.time.Instant.now());
    transactions.executeWithoutResult(
        tx -> {
          reviews.receive(pending);
          verifyNoInteractions(signal);
          tx.setRollbackOnly();
        });
    assertEquals(false, inbox.existsByEventId(pending.eventId()));
    reviews.receive(pending);
    reviews.receive(pending);
    reviews.receive(
        new com.doan1.events.BookingAdminReviewEvent(
            UUID.randomUUID(),
            "BookingAdminReviewClosed",
            bookingId,
            "CANCELLED",
            java.time.Instant.now()));
    var saved =
        service.forAdmin().stream().filter(item -> bookingId.equals(item.relatedId())).toList();
    assertEquals(1, saved.size());
    assertEquals("BOOKING", saved.getFirst().relatedType());
    assertEquals("BookingPendingAdminReview", saved.getFirst().eventType());
    assertEquals(0, service.forUser(bookingId).size());
    verify(signal, times(2)).run();
    unsubscribe.run();
    verifyNoInteractions(channel);
  }

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry registry) {
    JwtTestKeys.registerPublicKey(registry);
  }

  @Autowired ProviderEventConsumer consumer;
  @Autowired NotificationRepository inbox;
  @Autowired TransactionTemplate transactions;
  @MockitoBean NotificationChannel channel;

  @Test
  void sendsOnlyAfterCommitAndNeverOnRollback() {
    when(channel.isEnabled()).thenReturn(true);
    UUID account = UUID.randomUUID();
    var event =
        new ProviderDecisionEvent(
            UUID.randomUUID(), "ProviderApproved", UUID.randomUUID(), account, null, null);
    transactions.executeWithoutResult(
        tx -> {
          consumer.receive(event);
          tx.setRollbackOnly();
        });
    verifyNoInteractions(channel);
    transactions.executeWithoutResult(
        tx -> {
          consumer.receive(event);
          verifyNoInteractions(channel);
        });
    verify(channel).send(eq(account), eq("PROVIDER"), anyString(), anyString());
  }

  @Test
  void bothCategoryDecisionsPersistWithoutTruncationAndDeduplicate() {
    UUID account = UUID.randomUUID();
    for (String type : List.of("ProviderCategoryApproved", "ProviderCategoryRejected")) {
      var event =
          new ProviderDecisionEvent(
              UUID.randomUUID(), type, UUID.randomUUID(), account, "reason", "repair");
      consumer.receive(event);
      consumer.receive(event);
    }
    var saved = inbox.findByRecipientIdOrderByCreatedAtDesc(account);
    assertEquals(2, saved.size());
    saved.forEach(row -> assertEquals("PROVIDER_CATEGORY", row.getRelatedType()));
  }
}
