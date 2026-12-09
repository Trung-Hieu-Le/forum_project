package com.forum.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Typed view of every {@code app.*} setting. Defaults live here, environment-specific values in
 * {@code application.yml} (overridable by env vars), so no class needs {@code @Value} or {@code System.getenv}.
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
    @NotBlank @DefaultValue("http://localhost:8888") String frontendUrl,
    @DefaultValue Mail mail,
    @DefaultValue Auth auth,
    @DefaultValue Google google,
    @DefaultValue Upload upload,
    @Valid Kafka kafka,
    @DefaultValue Seed seed,
    @DefaultValue Cors cors
) {

    public record Mail(@NotBlank @DefaultValue("noreply@forum.local") String from) {}

    public record Auth(
        @DefaultValue("true") boolean requireEmailVerification,
        /** Set false only for plain-HTTP local runs; always true behind HTTPS. */
        @DefaultValue("true") boolean refreshCookieSecure,
        /** Scales every auth rate limit. Leave at 1; only the end-to-end test stack raises it (many logins from one IP). */
        @DefaultValue("1") @Min(1) int rateLimitMultiplier,
        /** Wrong passwords for one account before logins to it are refused. */
        @DefaultValue("10") @Min(1) int maxFailedLogins,
        /** How long the account refuses logins once the limit is reached. */
        @DefaultValue("15") @Min(1) int lockoutMinutes
    ) {}

    /** Google sign-in (authorization code + PKCE). Both values come from the environment; blank = feature off. */
    public record Google(String clientId, String clientSecret) {
        public boolean configured() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
    }

    public record Upload(@NotBlank @DefaultValue("uploads") String dir) {}

    /** Topic names are also referenced by {@code @KafkaListener} placeholders, so they live in application.yml. */
    public record Kafka(@Valid Topics topics) {
        public record Topics(@NotBlank String threadEvents, @NotBlank String commentEvents) {}
    }

    /** Optional admin created on first start (docker profile); blank = none. */
    public record Seed(String adminPassword) {}

    /** Browser origins allowed by CORS and WebSocket handshakes. */
    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }
}
