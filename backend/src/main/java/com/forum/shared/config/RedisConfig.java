package com.forum.shared.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

import java.time.Duration;
import java.util.Map;

@Configuration
// Cache advice wraps the transaction advice (smaller order = outer). @CacheEvict therefore runs after the
// commit: evicting before it lets a concurrent reader re-cache the old row. A cache hit also skips opening
// a read-only transaction.
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
public class RedisConfig {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    private static final Map<String, Duration> TTL_BY_CACHE = Map.of(
        "threadFeed", Duration.ofMinutes(5),
        "threadDetail", Duration.ofMinutes(10),
        "topicsList", Duration.ofHours(1),
        "unreadCount", Duration.ofHours(2)
    );

    /**
     * Values are stored as typed JSON. The validator is an allow-list rather than "any class":
     * whatever sits in Redis must never be able to make us instantiate an arbitrary type.
     */
    private static GenericJacksonJsonRedisSerializer valueSerializer() {
        return GenericJacksonJsonRedisSerializer.builder()
            .enableDefaultTyping(BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.forum.")
                .allowIfSubType("java.util.")
                .allowIfSubType("java.time.")
                .allowIfSubType("java.lang.")
                .build())
            .build();
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
            .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
            .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer()))
            // Entries carry class names and date formats: bump the version whenever a cached DTO changes shape,
            // otherwise the previous release's entries fail to deserialize.
            .prefixCacheNameWith("v2::")
            .entryTtl(DEFAULT_TTL);

        RedisCacheManager.RedisCacheManagerBuilder builder =
            RedisCacheManager.builder(connectionFactory).cacheDefaults(defaults);
        TTL_BY_CACHE.forEach((name, ttl) -> builder.withCacheConfiguration(name, defaults.entryTtl(ttl)));
        return builder.build();
    }
}
