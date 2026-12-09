package com.forum.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("jwt")
public record JwtProperties(
    @NotBlank String secret,
    /** Access token lifetime: short, since it cannot be revoked individually. */
    @Positive @DefaultValue("900000") long expirationMs,
    /** Refresh token lifetime (sliding: every rotation issues a new full-length token). */
    @Positive @DefaultValue("604800000") long refreshExpirationMs
) {}
