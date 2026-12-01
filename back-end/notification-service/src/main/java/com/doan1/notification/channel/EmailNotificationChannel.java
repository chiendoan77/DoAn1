package com.doan1.notification.channel;

import com.doan1.notification.client.IdentityAccountClient;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class EmailNotificationChannel implements NotificationChannel {
    private final IdentityAccountClient identityAccountClient;
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final int maxAttempts;
    private final long retryDelayMillis;

    public EmailNotificationChannel(
            IdentityAccountClient identityAccountClient,
            JavaMailSender mailSender,
            @Value("${notification.channels.email.enabled:false}") boolean enabled,
            @Value("${notification.channels.email.from:no-reply@nhatot.vn}") String from,
            @Value("${notification.channels.email.retry.max-attempts:3}") int maxAttempts,
            @Value("${notification.channels.email.retry.delay-ms:250}") long retryDelayMillis) {
        this.identityAccountClient = identityAccountClient;
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        if (maxAttempts < 1 || maxAttempts > 3 || retryDelayMillis < 0 || retryDelayMillis > 10_000) {
            throw new IllegalArgumentException("Invalid notification email retry configuration.");
        }
        this.maxAttempts = maxAttempts;
        this.retryDelayMillis = retryDelayMillis;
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
            return;
        }
        String recipientEmail = identityAccountClient.getEmail(recipientId);
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipientEmail);
            helper.setSubject(title);
            helper.setText(content, false);
        } catch (MessagingException exception) {
            throw new IllegalStateException("Could not compose notification email.", exception);
        }
        sendWithRetry(message);
    }

    private void sendWithRetry(MimeMessage message) {
        MailException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                mailSender.send(message);
                return;
            } catch (MailException exception) {
                lastFailure = exception;
                if (attempt < maxAttempts) {
                    pauseBeforeRetry(attempt);
                }
            }
        }
        throw new IllegalStateException("Notification email delivery failed after " + maxAttempts + " attempts.",
                lastFailure);
    }

    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(retryDelayMillis * attempt);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Notification email retry was interrupted.", exception);
        }
    }
}
