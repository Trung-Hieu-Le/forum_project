package com.forum.bootstrap;

import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;

import com.forum.shared.config.AppProperties;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

/**
 * Seeds demo data for non-production profiles.
 * <ul>
 *   <li>{@code dev}/{@code local}: well-known demo accounts (never reachable from a deployed stack).</li>
 *   <li>{@code docker}: no default credentials. An admin is created only when
 *       {@code APP_SEED_ADMIN_PASSWORD} (min {@value #MIN_PASSWORD_LENGTH} chars) is provided.</li>
 * </ul>
 */
@Configuration
@Profile({"dev", "local", "docker"})
class DataInitializer {
    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);
    static final int MIN_PASSWORD_LENGTH = 12;

    private record SeedAccount(String username, String email, String password, UserRole role, String fullname) {}

    private static final List<SeedAccount> DEMO_ACCOUNTS = List.of(
        new SeedAccount("admin", "admin@forum.com", "admin123", UserRole.ADMIN, "Admin User"),
        new SeedAccount("user", "user@forum.com", "user123", UserRole.USER, "Regular User"),
        new SeedAccount("moderator", "moderator@forum.com", "moderator123", UserRole.MODERATOR, "Moderator User")
    );

    private record SeedTopic(String name, String description) {}

    private static final List<SeedTopic> TOPICS = List.of(
        new SeedTopic("General Discussion", "General topics and discussions"),
        new SeedTopic("Tech Tips", "Technology tips and tricks"),
        new SeedTopic("Questions & Answers", "Ask and answer questions"),
        new SeedTopic("Announcements", "Official announcements")
    );

    @Bean
    public CommandLineRunner initData(
        UserRepository userRepository,
        TopicRepository topicRepository,
        PasswordEncoder passwordEncoder,
        Environment environment,
        AppProperties properties
    ) {
        return args -> {
            if (environment.acceptsProfiles(Profiles.of("dev", "local"))) {
                DEMO_ACCOUNTS.forEach(account -> seedUser(userRepository, passwordEncoder, account));
            } else {
                seedConfiguredAdmin(userRepository, passwordEncoder, properties.seed().adminPassword());
            }
            TOPICS.forEach(topic -> seedTopicIfMissing(topicRepository, topic));
        };
    }

    private void seedConfiguredAdmin(UserRepository userRepository, PasswordEncoder encoder, String password) {
        if (password == null || password.isBlank()) {
            logger.info("No admin account seeded (set APP_SEED_ADMIN_PASSWORD to create one)");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                "APP_SEED_ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        seedUser(userRepository, encoder,
            new SeedAccount("admin", "admin@forum.com", password, UserRole.ADMIN, "Admin User"));
    }

    private void seedUser(UserRepository userRepository, PasswordEncoder encoder, SeedAccount account) {
        if (userRepository.existsByUsername(account.username())) {
            return;
        }
        User user = new User(account.username(), account.email(), encoder.encode(account.password()), account.role());
        user.setFullname(account.fullname());
        userRepository.save(user);
        logger.info("Seeded {} account '{}'", account.role(), account.username());
    }

    private void seedTopicIfMissing(TopicRepository topicRepository, SeedTopic seed) {
        if (topicRepository.findByName(seed.name()).isPresent()) {
            return;
        }
        Topic topic = new Topic();
        topic.setName(seed.name());
        topic.setDescription(seed.description());
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        topicRepository.save(topic);
        logger.info("Seeded topic: {}", seed.name());
    }
}
