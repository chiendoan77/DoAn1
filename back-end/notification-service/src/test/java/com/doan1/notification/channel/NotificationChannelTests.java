package com.doan1.notification.channel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.doan1.notification.entity.Notification;
import com.doan1.notification.repository.NotificationRepository;
import com.doan1.notification.service.NotificationService;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationChannelTests {

  @Test
  void dispatchesToEnabledChannelOnBookingNotification() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationChannel enabledChannel = mock(NotificationChannel.class);
    when(enabledChannel.isEnabled()).thenReturn(true);

    NotificationChannel disabledChannel = mock(NotificationChannel.class);
    when(disabledChannel.isEnabled()).thenReturn(false);

    NotificationService service =
        new NotificationService(
            repository, List.of(enabledChannel, disabledChannel), Clock.systemUTC());

    UUID eventId = UUID.randomUUID();
    UUID recipientId = UUID.randomUUID();
    when(repository.existsByEventId(eventId)).thenReturn(false);

    service.saveBookingNotification(
        eventId,
        recipientId,
        "CUSTOMER",
        "BookingCompleted",
        UUID.randomUUID(),
        "BOOKING",
        "Lịch hẹn đã hoàn tất.");

    verify(repository).save(any(Notification.class));
    verify(enabledChannel)
        .send(
            eq(recipientId),
            eq("CUSTOMER"),
            contains("BookingCompleted"),
            eq("Lịch hẹn đã hoàn tất."));
    verify(disabledChannel, never()).send(any(), any(), any(), any());
  }

  @Test
  void sendsLocalizedTitleForProviderApproval() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationChannel enabledChannel = mock(NotificationChannel.class);
    when(enabledChannel.isEnabled()).thenReturn(true);
    NotificationService service =
        new NotificationService(repository, List.of(enabledChannel), Clock.systemUTC());
    UUID eventId = UUID.randomUUID();
    UUID recipientId = UUID.randomUUID();
    when(repository.existsByEventId(eventId)).thenReturn(false);

    service.saveBookingNotification(
        eventId,
        recipientId,
        "PROVIDER",
        "ProviderApproved",
        UUID.randomUUID(),
        "PROFILE",
        "Hồ sơ nhà cung cấp của bạn đã được phê duyệt.");

    verify(enabledChannel)
        .send(
            eq(recipientId),
            eq("PROVIDER"),
            eq("Hồ sơ nhà cung cấp đã được duyệt"),
            eq("Hồ sơ nhà cung cấp của bạn đã được phê duyệt."));
  }

  @Test
  void keepsInboxNotificationWhenAnOptionalChannelFails() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationChannel failingChannel = mock(NotificationChannel.class);
    when(failingChannel.isEnabled()).thenReturn(true);
    when(failingChannel.name()).thenReturn("TEST");
    doThrow(new IllegalStateException("delivery failed"))
        .when(failingChannel)
        .send(any(), any(), any(), any());
    NotificationService service =
        new NotificationService(repository, List.of(failingChannel), Clock.systemUTC());
    UUID eventId = UUID.randomUUID();

    when(repository.existsByEventId(eventId)).thenReturn(false);
    org.junit.jupiter.api.Assertions.assertDoesNotThrow(
        () ->
            service.saveBookingNotification(
                eventId,
                UUID.randomUUID(),
                "CUSTOMER",
                "BookingCompleted",
                UUID.randomUUID(),
                "BOOKING",
                "Lịch hẹn đã hoàn tất."));

    verify(repository).save(any(Notification.class));
  }
}
