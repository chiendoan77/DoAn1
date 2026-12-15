package com.doan1.notification.repository;

import com.doan1.notification.entity.Notification;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
  boolean existsByEventId(UUID eventId);

  List<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId);

  List<Notification> findByRecipientRoleOrderByCreatedAtDesc(String recipientRole);

  Page<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId, Pageable pageable);

  Page<Notification> findByRecipientRoleOrderByCreatedAtDesc(
      String recipientRole, Pageable pageable);
}
