package com.doan1.notification.event;

import com.doan1.events.BookingAdminReviewEvent;
import com.doan1.notification.service.NotificationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class BookingAdminReviewConsumer {
  private final NotificationService inbox;

  public BookingAdminReviewConsumer(NotificationService inbox) {
    this.inbox = inbox;
  }

  @RabbitListener(queues = "notifications.booking.admin-review")
  public void receive(BookingAdminReviewEvent event) {
    if ("BookingPendingAdminReview".equals(event.eventType())
        && "PENDING_ADMIN_REVIEW".equals(event.status())) {
      inbox.saveAdminNotification(
          event.eventId(),
          event.eventType(),
          event.bookingId(),
          "BOOKING",
          "Có lịch hẹn lặp cần Admin xét duyệt.");
    } else if ("BookingAdminReviewClosed".equals(event.eventType())) {
      inbox.adminWorkChanged();
    } else {
      throw new IllegalArgumentException("Unsupported booking review event");
    }
  }
}
