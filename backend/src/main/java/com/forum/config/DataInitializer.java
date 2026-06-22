package com.forum.config;

import com.forum.entity.User;
import com.forum.enums.UserRole;
import com.forum.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
@Profile("!production")
public class DataInitializer {
    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    public CommandLineRunner initData(UserRepository userRepository, PasswordEncoder passwordEncoder) {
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
        };
    }
}
