package com.doan1.identity.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
public class PasswordResetEmailSender {
    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String publicUrl;

    public PasswordResetEmailSender(JavaMailSender mailSender,
            @Value("${identity.password-reset-email.enabled:false}") boolean enabled,
            @Value("${identity.password-reset-email.from:no-reply@nhatot.vn}") String from,
            @Value("${identity.password-reset-email.public-url:http://localhost:3000}") String publicUrl) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.publicUrl = publicUrl.replaceAll("/$", "");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void send(String email, String name, String token) throws MailException {
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject("Đặt lại mật khẩu Nhà Tốt");
            String link = publicUrl + "/reset-password?token="
                    + URLEncoder.encode(token, StandardCharsets.UTF_8);
            helper.setText("Xin chào " + name + ",\n\n"
                    + "Để đặt lại mật khẩu, mở liên kết sau trong vòng 1 giờ:\n" + link + "\n\n"
                    + "Nếu bạn không yêu cầu thao tác này, hãy bỏ qua email.\nNhà Tốt", false);
        } catch (MessagingException exception) {
            throw new IllegalStateException("Không thể tạo email đặt lại mật khẩu.", exception);
        }
        mailSender.send(message);
    }
}
