package com.doan1.notification;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.doan1.events.PackageEvent;
import com.doan1.notification.event.PackageEventConsumer;
import com.doan1.notification.service.NotificationService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PackageEventConsumerTests {
  @Test
  void forwardsPackageApprovedEventToService() {
    NotificationService service = mock(NotificationService.class);
    PackageEventConsumer consumer = new PackageEventConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();
    PackageEvent event =
        new PackageEvent(
            eventId,
            "PackageApproved",
            packageId,
            UUID.randomUUID(),
            accountId,
            UUID.randomUUID(),
            null,
            Instant.now());

    consumer.receive(event);

    verify(service)
        .savePackageNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("PackageApproved"),
            eq(packageId),
            contains("Gói dịch vụ đã được duyệt"));
  }

  @Test
  void rejectedEventIncludesAdminReasonInProviderNotification() {
    NotificationService service = mock(NotificationService.class);
    PackageEventConsumer consumer = new PackageEventConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID packageId = UUID.randomUUID();
    PackageEvent event =
        new PackageEvent(
            eventId,
            "PackageRejected",
            packageId,
            UUID.randomUUID(),
            accountId,
            UUID.randomUUID(),
            "Thiếu thông tin",
            Instant.now());

    consumer.receive(event);

    verify(service)
        .savePackageNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("PackageRejected"),
            eq(packageId),
            contains("Thiếu thông tin"));
  }

  @Test
  void submissionStillGoesToAdminInboxWithoutProviderAccount() {
    NotificationService service = mock(NotificationService.class);
    PackageEvent event =
        new PackageEvent(
            UUID.randomUUID(),
            "PackageSubmitted",
            UUID.randomUUID(),
            UUID.randomUUID(),
            null,
            null,
            null,
            Instant.now());

    new PackageEventConsumer(service).receive(event);

    verify(service)
        .savePackageNotification(
            eq(event.eventId()),
            isNull(),
            eq("ADMIN"),
            eq("PackageSubmitted"),
            eq(event.packageId()),
            anyString());
  }

  @Test
  void legacyProviderEventCannotUseProfileAsRecipient() {
    NotificationService service = mock(NotificationService.class);
    PackageEventConsumer consumer = new PackageEventConsumer(service);
    PackageEvent event =
        new PackageEvent(
            UUID.randomUUID(),
            "PackageDeactivated",
            UUID.randomUUID(),
            UUID.randomUUID(),
            null,
            UUID.randomUUID(),
            null,
            Instant.now());

    assertThrows(IllegalArgumentException.class, () -> consumer.receive(event));
    verifyNoInteractions(service);
  }
}
