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
    private final String host;
    private final int port;
    private final String fromEmail;

    public EmailNotificationChannel(
            @Value("${notification.channels.email.enabled:false}") boolean enabled,
            @Value("${notification.channels.email.host:localhost}") String host,
            @Value("${notification.channels.email.port:1025}") int port,
            @Value("${notification.channels.email.from:no-reply@nhatot.vn}") String fromEmail) {
        this.enabled = enabled;
        this.host = host;
        this.port = port;
        this.fromEmail = fromEmail;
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
            log.debug("Email notification is disabled. Skipping message to {}: {}", recipientId, title);
            return;
        }
        // In local/sandbox development or MailHog container, dispatch email format log / mock socket
        log.info("[EMAIL CHANNEL DISPATCH] Host: {}:{} | From: {} | To recipient: {} ({}) | Subject: {} | Content: {}",
                host, port, fromEmail, recipientId, recipientRole, title, content);
    }
}
