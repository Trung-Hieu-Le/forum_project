package com.forum.auth;

import com.forum.shared.config.AppProperties;
import com.forum.shared.mail.MailDispatcher;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.mail.host")
class MailPasswordResetNotifier implements PasswordResetNotifier {

    private final MailDispatcher mail;
    private final String frontendUrl;
    private final String from;

    public MailPasswordResetNotifier(MailDispatcher mail, AppProperties properties) {
        this.mail = mail;
        this.frontendUrl = properties.frontendUrl();
        this.from = properties.mail().from();
    }

    @Override
    public void sendResetLink(String email, String rawToken) {
        mail.send(from, email, "Reset your password",
            "Use this link to reset your password (valid for 1 hour):\n"
                + frontendUrl + "/reset-password?token=" + rawToken);
    }
}
