package com.doan1.notification;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.doan1.events.ProviderDecisionEvent;
import com.doan1.notification.event.ProviderEventConsumer;
import com.doan1.notification.service.NotificationService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProviderEventConsumerTests {

  @Test
  void forwardsProviderApprovedEventToService() {
    NotificationService service = mock(NotificationService.class);
    ProviderEventConsumer consumer = new ProviderEventConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID profileId = UUID.randomUUID();
    ProviderDecisionEvent event =
        new ProviderDecisionEvent(eventId, "ProviderApproved", profileId, accountId, null, null);

    consumer.receive(event);

    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("ProviderApproved"),
            eq(profileId),
            eq("PROFILE"),
            contains("phê duyệt"));
  }

  @Test
  void rejectedEventIncludesReasonInNotification() {
    NotificationService service = mock(NotificationService.class);
    ProviderEventConsumer consumer = new ProviderEventConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID profileId = UUID.randomUUID();
    ProviderDecisionEvent event =
        new ProviderDecisionEvent(
            eventId, "ProviderRejected", profileId, accountId, "Địa chỉ không tồn tại", null);

    consumer.receive(event);

    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("ProviderRejected"),
            eq(profileId),
            eq("PROFILE"),
            contains("Địa chỉ không tồn tại"));
  }

  @Test
  void categoryDecisionIncludesCategoryAndRejectionReason() {
    NotificationService service = mock(NotificationService.class);
    ProviderEventConsumer consumer = new ProviderEventConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    UUID profileId = UUID.randomUUID();
    ProviderDecisionEvent event =
        new ProviderDecisionEvent(
            eventId, "ProviderCategoryRejected", profileId, accountId, "Thiếu giấy tờ", "repair");

    consumer.receive(event);

    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("ProviderCategoryRejected"),
            eq(profileId),
            eq("PROVIDER_CATEGORY"),
            contains("repair"));
    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(accountId),
            eq("PROVIDER"),
            eq("ProviderCategoryRejected"),
            eq(profileId),
            eq("PROVIDER_CATEGORY"),
            contains("Thiếu giấy tờ"));
  }
}
