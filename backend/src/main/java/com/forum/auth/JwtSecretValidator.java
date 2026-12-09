package com.forum.auth;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Fails fast when a deployed profile runs with a missing, short or placeholder JWT secret.
 * The dev/local/test profiles may keep the built-in development key.
 */
@Configuration
class JwtSecretValidator {

    static final int MIN_SECRET_BYTES = 32;
    private static final int MIN_DISTINCT_CHARS = 12;
    private static final List<String> PLACEHOLDER_MARKERS =
        List.of("change", "default", "example", "placeholder", "secret_key", "your_", "dev_only");

    private final String jwtSecret;
    private final Environment environment;

    public JwtSecretValidator(JwtProperties properties, Environment environment) {
        this.jwtSecret = properties.secret();
        this.environment = environment;
    }

    @PostConstruct
    void validateOnStartup() {
        if (!environment.acceptsProfiles(Profiles.of("dev", "local", "test"))) {
            validate(jwtSecret);
        }
    }

    static void validate(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not set");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        String lower = secret.toLowerCase(Locale.ROOT);
        if (PLACEHOLDER_MARKERS.stream().anyMatch(lower::contains)) {
            throw new IllegalStateException(
                "JWT_SECRET looks like a placeholder; generate one with: openssl rand -base64 48");
        }
        if (secret.chars().boxed().collect(Collectors.toSet()).size() < MIN_DISTINCT_CHARS) {
            throw new IllegalStateException("JWT_SECRET has too little entropy; use: openssl rand -base64 48");
        }
    }
}
