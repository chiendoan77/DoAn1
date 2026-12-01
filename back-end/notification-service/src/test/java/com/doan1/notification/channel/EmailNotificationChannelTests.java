package com.doan1.notification.channel;

import com.doan1.notification.client.IdentityAccountClient;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailNotificationChannelTests {
    @Test
    void looksUpRecipientAndSendsPlainTextEmail() throws Exception {
        IdentityAccountClient identity = mock(IdentityAccountClient.class);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        UUID accountId = UUID.randomUUID();
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(identity.getEmail(accountId)).thenReturn("customer@example.com");
        when(mailSender.createMimeMessage()).thenReturn(message);

        EmailNotificationChannel channel = new EmailNotificationChannel(
                identity, mailSender, true, "no-reply@example.com", 3, 0);
        channel.send(accountId, "CUSTOMER", "Lịch hẹn đã hoàn tất", "Nội dung thông báo.");

        verify(mailSender).send(message);
        assertEquals("customer@example.com", message.getAllRecipients()[0].toString());
        assertEquals("Lịch hẹn đã hoàn tất", message.getSubject());
        assertEquals("Nội dung thông báo.", message.getContent());
    }

    @Test
    void retriesMailFailureOnlyUpToConfiguredAttemptLimit() {
        IdentityAccountClient identity = mock(IdentityAccountClient.class);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        UUID accountId = UUID.randomUUID();
        when(identity.getEmail(accountId)).thenReturn("customer@example.com");
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(MimeMessage.class));

        EmailNotificationChannel channel = new EmailNotificationChannel(
                identity, mailSender, true, "no-reply@example.com", 3, 0);

        assertThrows(IllegalStateException.class,
                () -> channel.send(accountId, "CUSTOMER", "Subject", "Content"));

        verify(mailSender, times(3)).send(any(MimeMessage.class));
    }

    @Test
    void retriesTransientMailFailureThenSucceeds() {
        IdentityAccountClient identity = mock(IdentityAccountClient.class);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        UUID accountId = UUID.randomUUID();
        when(identity.getEmail(accountId)).thenReturn("customer@example.com");
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("Temporary SMTP failure"))
                .doNothing()
                .when(mailSender).send(any(MimeMessage.class));

        EmailNotificationChannel channel = new EmailNotificationChannel(
                identity, mailSender, true, "no-reply@example.com", 3, 0);

        channel.send(accountId, "CUSTOMER", "Subject", "Content");

        verify(mailSender, times(2)).send(any(MimeMessage.class));
    }

    @Test
    void doesNotLookUpOrSendWhenDisabled() {
        IdentityAccountClient identity = mock(IdentityAccountClient.class);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailNotificationChannel channel = new EmailNotificationChannel(
                identity, mailSender, false, "no-reply@example.com", 3, 0);

        channel.send(UUID.randomUUID(), "CUSTOMER", "Subject", "Content");

        verifyNoInteractions(identity, mailSender);
    }
}
