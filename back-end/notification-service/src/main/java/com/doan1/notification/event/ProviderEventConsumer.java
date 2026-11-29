package com.doan1.notification.event;

import com.doan1.notification.service.NotificationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class ProviderEventConsumer {
    private final NotificationService notificationService;

    public ProviderEventConsumer(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @RabbitListener(queues = "notifications.provider")
    public void receive(ProviderDecisionEvent event) {
        String message = "ProviderApproved".equals(event.eventType())
                ? "Hồ sơ nhà cung cấp của bạn đã được phê duyệt."
                : "Hồ sơ nhà cung cấp của bạn bị từ chối: " + (event.reason() != null && !event.reason().isBlank() ? event.reason() : "Không có lý do cụ thể.");
        notificationService.saveBookingNotification(
                event.eventId(),
                event.identityAccountId(),
                "PROVIDER",
                event.eventType(),
                event.providerProfileId(),
                "PROFILE",
                message
        );
    }
}
