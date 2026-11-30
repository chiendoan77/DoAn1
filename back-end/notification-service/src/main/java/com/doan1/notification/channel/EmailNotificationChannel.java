package com.doan1.notification.channel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class EmailNotificationChannel implements NotificationChannel {
    private static final Logger log = LoggerFactory.getLogger(EmailNotificationChannel.class);

    private final boolean enabled;

    public EmailNotificationChannel(
            @Value("${notification.channels.email.enabled:false}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public String name() {
        return "EMAIL";
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void send(UUID recipientId, String recipientRole, String title, String content) {
        if (!enabled) {
            log.debug("Email notification channel is disabled.");
            return;
        }
        log.warn("Email channel is enabled, but recipient lookup and SMTP delivery are not implemented.");
    }
}
