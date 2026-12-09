package com.forum.auth;

import com.forum.shared.config.AppProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.forum.shared.util.Pii;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Fallback when spring.mail.host is not set. Link is DEBUG-only so tokens never reach INFO logs. */
@Service
@ConditionalOnProperty(name = "spring.mail.host", matchIfMissing = true, havingValue = "__disabled__")
class LoggingEmailVerificationNotifier implements EmailVerificationNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingEmailVerificationNotifier.class);

    private final String frontendUrl;

    public LoggingEmailVerificationNotifier(AppProperties properties) {
        this.frontendUrl = properties.frontendUrl();
    }

    @Override
    public void sendVerificationLink(String email, String rawToken) {
        log.warn("spring.mail.host not configured; verification email for {} was not sent", Pii.maskEmail(email));
        log.debug("Email verification link for {}: {}/verify-email?token={}", email, frontendUrl, rawToken);
    }
}
