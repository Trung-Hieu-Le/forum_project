package com.forum.service.impl;

import com.forum.service.PasswordResetNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!production")
@ConditionalOnMissingBean(PasswordResetNotifier.class)
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {
    private static final Logger log = LoggerFactory.getLogger(LoggingPasswordResetNotifier.class);

    @Value("${app.frontend-url:http://localhost:8888}")
    private String frontendUrl;

    @Override
    public void sendResetLink(String email, String rawToken) {
        // DEBUG only — never promote to INFO (token would leak via log aggregators).
        log.debug("Password reset link for {}: {}/reset-password?token={}",
            email, frontendUrl, rawToken);
    }
}
