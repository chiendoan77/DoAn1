package com.doan1.notification;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.doan1.events.BookingCancelledEvent;
import com.doan1.notification.event.BookingCancelledConsumer;
import com.doan1.notification.service.NotificationService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookingCancelledConsumerTests {

  @Test
  void customerCancelledCreatesNotificationForProvider() {
    NotificationService service = mock(NotificationService.class);
    BookingCancelledConsumer consumer = new BookingCancelledConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID bookingId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID providerId = UUID.randomUUID();

    BookingCancelledEvent event =
        new BookingCancelledEvent(
            eventId,
            "BookingCancelled",
            bookingId,
            customerId,
            providerId,
            "CUSTOMER",
            "Bận việc đột xuất",
            Instant.now());

    consumer.receive(event);

    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(providerId),
            eq("PROVIDER"),
            eq("BookingCancelled"),
            eq(bookingId),
            eq("BOOKING"),
            contains("Khách hàng đã hủy lịch hẹn"));
  }

  @Test
  void providerCancelledCreatesNotificationForCustomer() {
    NotificationService service = mock(NotificationService.class);
    BookingCancelledConsumer consumer = new BookingCancelledConsumer(service);
    UUID eventId = UUID.randomUUID();
    UUID bookingId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    UUID providerId = UUID.randomUUID();

    BookingCancelledEvent event =
        new BookingCancelledEvent(
            eventId,
            "BookingCancelled",
            bookingId,
            customerId,
            providerId,
            "PROVIDER",
            "Hỏng xe",
            Instant.now());

    consumer.receive(event);

    verify(service)
        .saveBookingNotification(
            eq(eventId),
            eq(customerId),
            eq("CUSTOMER"),
            eq("BookingCancelled"),
            eq(bookingId),
            eq("BOOKING"),
            contains("Nhà cung cấp đã hủy lịch hẹn"));
  }
}
