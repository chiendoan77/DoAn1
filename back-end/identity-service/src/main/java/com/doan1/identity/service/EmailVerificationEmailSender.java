package com.doan1.identity.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class EmailVerificationEmailSender {
    private final JavaMailSender mailSender;
    private final String from;

    public EmailVerificationEmailSender(JavaMailSender mailSender,
            @Value("${identity.password-reset-email.from:no-reply@nhatot.vn}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public void send(String email, String name, String code) {
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject("Mã xác thực email Nhà Tốt");
            helper.setText("Xin chào " + name + ",\n\n"
                    + "Mã xác thực email của bạn là: " + code + "\n"
                    + "Mã có hiệu lực trong 10 phút và chỉ sử dụng được một lần.\n\n"
                    + "Nếu bạn không đăng ký tài khoản Nhà Tốt, hãy bỏ qua email này.", false);
        } catch (MessagingException exception) {
            throw new IllegalStateException("Không thể tạo email xác thực.", exception);
        }
        mailSender.send(message);
    }
}
