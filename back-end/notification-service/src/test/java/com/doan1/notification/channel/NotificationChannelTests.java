package com.doan1.notification.channel;

import com.doan1.notification.entity.Notification;
import com.doan1.notification.repository.NotificationRepository;
import com.doan1.notification.service.NotificationService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationChannelTests {

    @Test
    void dispatchesToEnabledChannelOnBookingNotification() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationChannel enabledChannel = mock(NotificationChannel.class);
        when(enabledChannel.isEnabled()).thenReturn(true);

        NotificationChannel disabledChannel = mock(NotificationChannel.class);
        when(disabledChannel.isEnabled()).thenReturn(false);

        NotificationService service = new NotificationService(repository, List.of(enabledChannel, disabledChannel));

        UUID eventId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        when(repository.existsByEventId(eventId)).thenReturn(false);

        service.saveBookingNotification(
                eventId, recipientId, "CUSTOMER", "BookingCompleted",
                UUID.randomUUID(), "BOOKING", "Lịch hẹn đã hoàn tất."
        );

        verify(repository).save(any(Notification.class));
        verify(enabledChannel).send(eq(recipientId), eq("CUSTOMER"), contains("BookingCompleted"), eq("Lịch hẹn đã hoàn tất."));
        verify(disabledChannel, never()).send(any(), any(), any(), any());
    }

    @Test
    void emailChannelLogsWhenEnabledAndSkipsWhenDisabled() {
        EmailNotificationChannel enabledChannel = new EmailNotificationChannel(true, "localhost", 1025, "no-reply@nhatot.vn");
        org.junit.jupiter.api.Assertions.assertTrue(enabledChannel.isEnabled());
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                enabledChannel.send(UUID.randomUUID(), "CUSTOMER", "Test Subject", "Test Content"));

        EmailNotificationChannel disabledChannel = new EmailNotificationChannel(false, "localhost", 1025, "no-reply@nhatot.vn");
        org.junit.jupiter.api.Assertions.assertFalse(disabledChannel.isEnabled());
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                disabledChannel.send(UUID.randomUUID(), "CUSTOMER", "Test Subject", "Test Content"));
    }
}
