package com.forum.service.impl;

import com.forum.service.PasswordResetNotifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.mail.host")
public class MailPasswordResetNotifier implements PasswordResetNotifier {

    private final JavaMailSender mailSender;
    private final String frontendUrl;
    private final String from;

    public MailPasswordResetNotifier(
        JavaMailSender mailSender,
        @Value("${app.frontend-url:http://localhost:8888}") String frontendUrl,
        @Value("${app.mail.from:noreply@forum.local}") String from
    ) {
        this.mailSender = mailSender;
        this.frontendUrl = frontendUrl;
        this.from = from;
    }

    @Override
    public void sendResetLink(String email, String rawToken) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Reset your password");
        message.setText(
            "Use this link to reset your password (valid for 1 hour):\n"
                + frontendUrl + "/reset-password?token=" + rawToken
        );
        mailSender.send(message);
    }
}
