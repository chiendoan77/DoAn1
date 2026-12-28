package com.doan1.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.doan1.events.ProviderDecisionEvent;
import com.doan1.notification.channel.NotificationChannel;
import com.doan1.notification.event.ProviderEventConsumer;
import com.doan1.notification.repository.NotificationRepository;
import com.doan1.security.test.JwtTestKeys;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:notification-persistence;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.rabbitmq.listener.simple.auto-startup=false",
      "notification.channels.email.enabled=false"
    })
class NotificationPersistenceTests {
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
