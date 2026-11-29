package com.doan1.notification.channel;

import java.util.UUID;

public interface NotificationChannel {
    String name();
    boolean isEnabled();
    void send(UUID recipientId, String recipientRole, String title, String content);
}
