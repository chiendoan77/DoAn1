package com.doan1.notification.event;

import com.doan1.events.BookingCompletedEvent;
import com.doan1.notification.service.NotificationService;
import com.doan1.security.Roles;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class BookingCompletedConsumer {

  private final NotificationService notificationService;

  public BookingCompletedConsumer(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @RabbitListener(queues = "notifications.booking")
  public void receive(BookingCompletedEvent event) {
    saveFor(
        event,
        event.customerAccountId(),
        Roles.CUSTOMER,
        "Lịch hẹn với " + event.providerName() + " đã hoàn tất.");
    saveFor(
        event,
        event.providerAccountId(),
        Roles.PROVIDER,
        "Lịch hẹn với " + event.customerName() + " đã hoàn tất.");
  }

  private void saveFor(BookingCompletedEvent event, UUID recipientId, String role, String message) {
    UUID notificationEventId =
        UUID.nameUUIDFromBytes(
            (event.eventId() + ":" + recipientId).getBytes(StandardCharsets.UTF_8));
    notificationService.saveBookingNotification(
        notificationEventId,
        recipientId,
        role,
        event.eventType(),
        event.bookingId(),
        "BOOKING",
        message);
  }
}
