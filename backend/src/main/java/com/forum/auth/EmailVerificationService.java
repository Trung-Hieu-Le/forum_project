package com.forum.auth;

import java.time.Duration;
import com.forum.shared.config.AppProperties;
import com.forum.shared.error.InvalidTokenException;
import com.forum.user.User;
import com.forum.user.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;

@Service
class EmailVerificationService {
    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long TOKEN_VALID_HOURS = 24;

    private final UserRepository userRepository;
    private final EmailVerificationNotifier notifier;
    private final boolean required;

    public EmailVerificationService(
        UserRepository userRepository,
        EmailVerificationNotifier notifier,
        AppProperties properties
    ) {
        this.userRepository = userRepository;
        this.notifier = notifier;
        this.required = properties.auth().requireEmailVerification();
    }

    public boolean isVerificationRequired() {
        return required;
    }

    @Transactional
    public void sendVerification(User user) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = HexFormat.of().formatHex(bytes);
        user.setEmailVerificationToken(TokenHashUtil.sha256(rawToken));
        user.setEmailVerificationExpiration(Instant.now().plus(Duration.ofHours(TOKEN_VALID_HOURS)));
        userRepository.save(user);

        try {
            notifier.sendVerificationLink(user.getEmail(), rawToken);
        } catch (RuntimeException e) {
            log.error("Failed to send verification email for user id={}", user.getId(), e);
        }
    }

    @Transactional
    public void verify(String token) {
        User user = userRepository.findByEmailVerificationToken(TokenHashUtil.sha256(token))
            .orElseThrow(() -> new InvalidTokenException("verifyEmail.invalidToken"));

        if (user.getEmailVerificationExpiration() == null
            || user.getEmailVerificationExpiration().isBefore(Instant.now())) {
            throw new InvalidTokenException("verifyEmail.tokenExpired");
        }

        user.setEmailVerified(true);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiration(null);
        userRepository.save(user);
    }

    @Transactional
    public void resend(String email) {
        userRepository.findByEmail(email)
            .filter(u -> !Boolean.TRUE.equals(u.getEmailVerified()))
            .ifPresent(this::sendVerification);
    }
}
