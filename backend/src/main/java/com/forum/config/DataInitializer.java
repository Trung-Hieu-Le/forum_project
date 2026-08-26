package com.forum.config;

import com.forum.entity.User;
import com.forum.entity.Topic;
import com.forum.enums.UserRole;
import com.forum.repository.UserRepository;
import com.forum.repository.TopicRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
@Profile({"dev", "local", "docker"})
public class DataInitializer {
    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    public CommandLineRunner initData(
        UserRepository userRepository,
        TopicRepository topicRepository,
        PasswordEncoder passwordEncoder
    ) {
        return args -> {
            // Seed admin user nếu chưa tồn tại
            if (!userRepository.existsByUsername("admin")) {
                User admin = new User(
                        "admin",
                        "admin@forum.com",
                        passwordEncoder.encode("admin123"),
                        UserRole.ADMIN
                );
                admin.setFullname("Admin User");
                userRepository.save(admin);
                logger.info("Initialized admin user (dev/test environment only)");
            }

            // Seed một user thường nếu chưa tồn tại
            if (!userRepository.existsByUsername("user")) {
                User user = new User(
                        "user",
                        "user@forum.com",
                        passwordEncoder.encode("user123"),
                        UserRole.USER
                );
                user.setFullname("Regular User");
                userRepository.save(user);
                logger.info("Initialized regular user (dev/test environment only)");
            }

            seedTopicIfMissing(topicRepository, "General Discussion", "General topics and discussions");
            seedTopicIfMissing(topicRepository, "Tech Tips", "Technology tips and tricks");
            seedTopicIfMissing(topicRepository, "Questions & Answers", "Ask and answer questions");
            seedTopicIfMissing(topicRepository, "Announcements", "Official announcements");
        };
    }

    private void seedTopicIfMissing(TopicRepository topicRepository, String name, String description) {
        if (!topicRepository.findByName(name).isPresent()) {
            Topic topic = new Topic();
            topic.setName(name);
            topic.setDescription(description);
            topic.setThreadCount(0);
            topic.setCommentCount(0);
            topicRepository.save(topic);
            logger.info("Initialized topic: {}", name);
        }
    }
}
