package com.forum.auth;

import com.forum.shared.config.AppProperties;
import com.forum.shared.mail.MailDispatcher;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.mail.host")
class MailEmailVerificationNotifier implements EmailVerificationNotifier {

    private final MailDispatcher mail;
    private final String frontendUrl;
    private final String from;

    public MailEmailVerificationNotifier(MailDispatcher mail, AppProperties properties) {
        this.mail = mail;
        this.frontendUrl = properties.frontendUrl();
        this.from = properties.mail().from();
    }

    @Override
    public void sendVerificationLink(String email, String rawToken) {
        mail.send(from, email, "Verify your email",
            "Use this link to verify your email address (valid for 24 hours):\n"
                + frontendUrl + "/verify-email?token=" + rawToken);
    }
}
