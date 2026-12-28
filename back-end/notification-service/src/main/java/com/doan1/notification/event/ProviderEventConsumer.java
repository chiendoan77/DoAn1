package com.doan1.notification.event;

import com.doan1.events.ProviderDecisionEvent;
import com.doan1.notification.service.NotificationService;
import com.doan1.security.Roles;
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
    if ("ProviderSubmitted".equals(event.eventType())) {
      notificationService.saveAdminNotification(
          event.eventId(),
          event.eventType(),
          event.providerProfileId(),
          "PROFILE",
          "Có hồ sơ nhà cung cấp cần duyệt.");
      return;
    }
    if ("ProviderCategoryRequested".equals(event.eventType())) {
      notificationService.saveAdminNotification(
          event.eventId(),
          event.eventType(),
          event.providerProfileId(),
          "PROVIDER_CATEGORY",
          "Có yêu cầu thêm danh mục " + event.categoryId() + ".");
      return;
    }
    if ("ProviderCategoryWithdrawn".equals(event.eventType())) {
      notificationService.adminWorkChanged();
      return;
    }
    String message =
        switch (event.eventType()) {
          case "ProviderApproved" -> "Hồ sơ nhà cung cấp của bạn đã được phê duyệt.";
          case "ProviderRejected" ->
              "Hồ sơ nhà cung cấp của bạn bị từ chối: "
                  + (event.reason() == null || event.reason().isBlank()
                      ? "Không có lý do cụ thể."
                      : event.reason());
          case "ProviderCategoryApproved" ->
              "Yêu cầu danh mục " + event.categoryId() + " đã được phê duyệt.";
          case "ProviderCategoryRejected" ->
              "Yêu cầu danh mục " + event.categoryId() + " bị từ chối: " + event.reason();
          default ->
              throw new IllegalArgumentException(
                  "Unsupported provider event type: " + event.eventType());
        };
    notificationService.saveBookingNotification(
        event.eventId(),
        event.identityAccountId(),
        Roles.PROVIDER,
        event.eventType(),
        event.providerProfileId(),
        event.categoryId() == null ? "PROFILE" : "PROVIDER_CATEGORY",
        message);
  }
}
