package com.doan1.notification.service;

import com.doan1.api.PaginationUtils;
import com.doan1.notification.channel.NotificationChannel;
import com.doan1.notification.dto.NotificationResponse;
import com.doan1.notification.entity.Notification;
import com.doan1.notification.repository.NotificationRepository;
import com.doan1.security.Roles;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class NotificationService {
  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationRepository notifications;
  private final List<NotificationChannel> channels;
  private final Clock clock;
  private final Set<Runnable> adminListeners = ConcurrentHashMap.newKeySet();

  public NotificationService(
      NotificationRepository notifications, List<NotificationChannel> channels, Clock clock) {
    this.notifications = notifications;
    this.channels = channels != null ? channels : List.of();
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<NotificationResponse> forUser(UUID accountId) {
    return forUser(accountId, 0, 20);
  }

  @Transactional(readOnly = true)
  public List<NotificationResponse> forUser(UUID accountId, int page, int size) {
    return notifications
        .findByRecipientIdOrderByCreatedAtDesc(
            accountId,
            PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)))
        .getContent()
        .stream()
        .map(NotificationService::toResponse)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<NotificationResponse> forAdmin() {
    return forAdmin(0, 20);
  }

  @Transactional(readOnly = true)
  public List<NotificationResponse> forAdmin(int page, int size) {
    return notifications
        .findByRecipientRoleOrderByCreatedAtDesc(
            Roles.ADMIN,
            PageRequest.of(PaginationUtils.safePage(page), PaginationUtils.safeSize(size)))
        .getContent()
        .stream()
        .map(NotificationService::toResponse)
        .toList();
  }

  @Transactional
  public void saveAdminNotification(
      UUID eventId, String type, UUID relatedId, String relatedType, String message) {
    if (notifications.existsByEventId(eventId)) return;
    notifications.save(
        new Notification(
            eventId, null, Roles.ADMIN, type, relatedId, relatedType, message, clock.instant()));
    adminWorkChanged();
  }

  public Runnable subscribeAdminWork(Runnable signal) {
    adminListeners.add(signal);
    return () -> adminListeners.remove(signal);
  }

  public void adminWorkChanged() {
    afterCommit(() -> adminListeners.forEach(Runnable::run));
  }

  @Transactional
  public void savePackageNotification(
      UUID eventId,
      UUID recipientId,
      String recipientRole,
      String eventType,
      UUID packageId,
      String message) {
    if (notifications.existsByEventId(eventId)) return;
    notifications.save(
        new Notification(
            eventId, recipientId, recipientRole, eventType, packageId, message, clock.instant()));
    adminWorkChanged();
    if (recipientId != null) {
      dispatchToChannels(
          recipientId, recipientRole, "Thông báo gói dịch vụ: " + eventType, message);
    }
  }

  @Transactional
  public void saveBookingNotification(
      UUID notificationEventId,
      UUID recipientId,
      String recipientRole,
      String eventType,
      UUID relatedId,
      String relatedType,
      String message) {
    if (notifications.existsByEventId(notificationEventId)) return;
    notifications.save(
        new Notification(
            notificationEventId,
            recipientId,
            recipientRole,
            eventType,
            relatedId,
            relatedType,
            message,
            clock.instant()));
    if ("PROFILE".equals(relatedType) || "PROVIDER_CATEGORY".equals(relatedType)) {
      adminWorkChanged();
    }
    dispatchToChannels(recipientId, recipientRole, titleFor(eventType), message);
  }

  private static String titleFor(String eventType) {
    return switch (eventType) {
      case "ProviderApproved" -> "Hồ sơ nhà cung cấp đã được duyệt";
      case "ProviderRejected" -> "Hồ sơ nhà cung cấp cần được cập nhật";
      case "ProviderCategoryApproved" -> "Danh mục dịch vụ đã được duyệt";
      case "ProviderCategoryRejected" -> "Yêu cầu danh mục dịch vụ bị từ chối";
      default -> "Thông báo cập nhật: " + eventType;
    };
  }

  private void dispatchToChannels(
      UUID recipientId, String recipientRole, String title, String content) {
    afterCommit(() -> deliver(recipientId, recipientRole, title, content));
  }

  private static void afterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              action.run();
            }
          });
    } else {
      action.run();
    }
  }

  private void deliver(UUID recipientId, String recipientRole, String title, String content) {
    for (NotificationChannel channel : channels) {
      try {
        if (channel.isEnabled()) {
          channel.send(recipientId, recipientRole, title, content);
        }
      } catch (RuntimeException exception) {
        log.warn(
            "Notification delivery through {} channel failed ({}).",
            channel.name(),
            exception.getClass().getSimpleName());
      }
    }
  }

  private static NotificationResponse toResponse(Notification n) {
    return new NotificationResponse(
        n.getId(),
        n.getEventType(),
        n.getPackageId(),
        n.getRelatedId(),
        n.getRelatedType(),
        n.getMessage(),
        n.getCreatedAt());
  }
}
