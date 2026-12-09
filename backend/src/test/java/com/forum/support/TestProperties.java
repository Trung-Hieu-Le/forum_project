package com.forum.support;

import com.forum.auth.JwtProperties;
import com.forum.shared.config.AppProperties;

import java.util.List;

/** Builders for configuration records so unit tests state only the setting they care about. */
public final class TestProperties {

    private TestProperties() {}

    public static AppProperties app() {
        return app("uploads", new AppProperties.Google(null, null), "");
    }

    public static AppProperties appWithUploadDir(String dir) {
        return app(dir, new AppProperties.Google(null, null), "");
    }

    public static AppProperties appWithGoogle(String clientId, String tokenInfoUrl) {
        return app("uploads", new AppProperties.Google(clientId, tokenInfoUrl), "");
    }

    public static AppProperties appWithSeedAdminPassword(String password) {
        return app("uploads", new AppProperties.Google(null, null), password);
    }

    private static AppProperties app(String uploadDir, AppProperties.Google google, String seedAdminPassword) {
        return new AppProperties(
            "http://localhost:8888",
            new AppProperties.Mail("noreply@forum.local"),
            new AppProperties.Auth(true, false, 1, 10, 15),
            google,
            new AppProperties.Upload(uploadDir),
            new AppProperties.Kafka(new AppProperties.Kafka.Topics("forum.thread-events", "forum.comment-events")),
            new AppProperties.Seed(seedAdminPassword),
            new AppProperties.Cors(List.of("http://localhost:5173")));
    }

    public static JwtProperties jwt(String secret) {
        return new JwtProperties(secret, 86_400_000L, 900_000L);
    }
}
