package com.forum.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

@Configuration
public class JwtSecretValidator {

    private static final String DEV_DEFAULT_SECRET =
        "default_dev_key_minimum_32_characters_for_dev_only_change_in_prod";

    @Value("${jwt.secret}")
    private String jwtSecret;

    private final Environment environment;

    public JwtSecretValidator(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    void validateSecret() {
        boolean isDevProfile = Arrays.stream(environment.getActiveProfiles())
            .anyMatch(p -> p.equals("dev") || p.equals("default") || p.isEmpty());

        if (!isDevProfile && (jwtSecret == null || jwtSecret.isBlank() || DEV_DEFAULT_SECRET.equals(jwtSecret))) {
            throw new IllegalStateException(
                "JWT_SECRET must be set to a strong random value in non-dev environments"
            );
        }
    }
}
