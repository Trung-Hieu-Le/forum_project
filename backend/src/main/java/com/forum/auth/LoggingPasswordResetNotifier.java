package com.forum.auth;

import com.forum.shared.config.AppProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Dev/docker fallback when mail is not configured.
 * {@code @ConditionalOnMissingBean} on a scanned {@code @Service} is unreliable —
 * use {@code matchIfMissing} so this only loads when {@code spring.mail.host} is absent.
 */
@Service
@Profile("!production")
@ConditionalOnProperty(name = "spring.mail.host", matchIfMissing = true, havingValue = "__disabled__")
class LoggingPasswordResetNotifier implements PasswordResetNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    private final String frontendUrl;

    public LoggingPasswordResetNotifier(AppProperties properties) {
        this.frontendUrl = properties.frontendUrl();
    }

    @Override
    public void sendResetLink(String email, String rawToken) {
        // DEBUG only — never promote to INFO (token would leak via log aggregators).
        log.debug("Password reset link for {}: {}/reset-password?token={}",
            email, frontendUrl, rawToken);
    }
}
