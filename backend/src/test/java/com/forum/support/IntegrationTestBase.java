package com.forum.support;

import com.forum.search.SearchDocumentRepository;
import com.forum.search.SearchService;
import com.forum.shared.web.RateLimitingInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base for tests that boot the full application against real MySQL (Flyway + schema validation) and Redis
 * (cache serialization). Containers start once per JVM and are shared by every subclass.
 * Kafka and Elasticsearch are replaced by mocks: their behaviour is covered by focused tests, and a broker or
 * an Elasticsearch node would only slow every context start-up down.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        MYSQL.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @MockitoBean SearchService searchService;
    @MockitoBean SearchDocumentRepository searchDocumentRepository;

    @Autowired protected MockMvc mockMvc;
    @Autowired private RateLimitingInterceptor rateLimiter;

    /** Every MockMvc request comes from 127.0.0.1; without this, tests would trip each other's limits. */
    @BeforeEach
    void resetRateLimits() {
        rateLimiter.reset();
    }
}
