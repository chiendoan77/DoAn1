package com.doan1.notification.event;

import com.doan1.events.BookingCancelledEvent;
import com.doan1.notification.service.NotificationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class BookingCancelledConsumer {
    private final NotificationService notificationService;

    public BookingCancelledConsumer(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @RabbitListener(queues = "notifications.booking.cancelled")
    public void receive(BookingCancelledEvent event) {
        boolean cancelledByCustomer = "CUSTOMER".equalsIgnoreCase(event.cancelledByRole());
        UUID recipientId = cancelledByCustomer ? event.providerAccountId() : event.customerAccountId();
        String recipientRole = cancelledByCustomer ? "PROVIDER" : "CUSTOMER";
        String who = cancelledByCustomer ? "Khách hàng" : "Nhà cung cấp";
        String reasonText = event.reason() != null && !event.reason().isBlank()
                ? " Lý do: " + event.reason()
                : "";
        String message = who + " đã hủy lịch hẹn." + reasonText;

        notificationService.saveBookingNotification(
                event.eventId(),
                recipientId,
                recipientRole,
                event.eventType(),
                event.bookingId(),
                "BOOKING",
                message
        );
    }
}
