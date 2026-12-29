package com.doan1.notification.event;

import com.doan1.events.PackageEvent;
import com.doan1.notification.service.NotificationService;
import com.doan1.security.Roles;
import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class PackageEventConsumer {

  private final NotificationService notificationService;

  public PackageEventConsumer(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @RabbitListener(queues = "${app.rabbitmq.queue}")
  public void receive(PackageEvent event) {
    boolean admin =
        "PackageSubmitted".equals(event.eventType())
            || "PackageResubmitted".equals(event.eventType());
    String role = admin ? Roles.ADMIN : Roles.PROVIDER;
    String message =
        switch (event.eventType()) {
          case "PackageSubmitted" -> "Có gói dịch vụ mới cần kiểm duyệt.";
          case "PackageResubmitted" -> "Có gói dịch vụ được gửi lại để kiểm duyệt.";
          case "PackageApproved" -> "Gói dịch vụ đã được duyệt và có thể hiển thị công khai.";
          case "PackageRejected" ->
              "Gói dịch vụ bị từ chối: " + (event.reason() == null ? "" : event.reason());
          case "PackageDeactivated" -> "Gói dịch vụ đã được ngừng hoạt động.";
          default ->
              throw new IllegalArgumentException("Unsupported package event: " + event.eventType());
        };
    if (!admin && event.providerAccountId() == null) {
      throw new IllegalArgumentException("Package event is missing the provider account ID.");
    }
    UUID recipientId = admin ? event.adminId() : event.providerAccountId();
    notificationService.savePackageNotification(
        event.eventId(), recipientId, role, event.eventType(), event.packageId(), message);
  }
}
