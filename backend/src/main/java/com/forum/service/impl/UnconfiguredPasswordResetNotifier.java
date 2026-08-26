package com.forum.service.impl;

import com.forum.service.PasswordResetNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Production fallback when spring.mail.host is not set.
 * Prefer configuring MailPasswordResetNotifier instead of relying on this.
 */
@Service
@Profile("production")
@ConditionalOnMissingBean(PasswordResetNotifier.class)
public class UnconfiguredPasswordResetNotifier implements PasswordResetNotifier {
    private static final Logger log = LoggerFactory.getLogger(UnconfiguredPasswordResetNotifier.class);

    @Override
    public void sendResetLink(String email, String rawToken) {
        log.error("Password reset requested for {} but spring.mail.host is not configured", email);
        throw new IllegalStateException(
            "Password reset mailer is not configured. Set spring.mail.host (and related properties)."
        );
    }
}
