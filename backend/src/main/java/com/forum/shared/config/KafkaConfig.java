package com.forum.shared.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    private static final int PARTITIONS = 3;
    private static final long RETRY_INTERVAL_MS = 1_000;
    private static final long RETRIES = 3;
    private static final String DEAD_LETTER_SUFFIX = ".DLT";

    @Bean
    public NewTopic threadEventsTopic(AppProperties properties) {
        return topic(properties.kafka().topics().threadEvents());
    }

    @Bean
    public NewTopic commentEventsTopic(AppProperties properties) {
        return topic(properties.kafka().topics().commentEvents());
    }

    @Bean
    public NewTopic threadEventsDeadLetterTopic(AppProperties properties) {
        return topic(properties.kafka().topics().threadEvents() + DEAD_LETTER_SUFFIX);
    }

    @Bean
    public NewTopic commentEventsDeadLetterTopic(AppProperties properties) {
        return topic(properties.kafka().topics().commentEvents() + DEAD_LETTER_SUFFIX);
    }

    /** Spring Boot applies this to every listener: 3 quick retries, then the record goes to {@code <topic>.DLT}. */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> template) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template,
                        (record, ex) -> new TopicPartition(record.topic() + DEAD_LETTER_SUFFIX, record.partition())),
            new FixedBackOff(RETRY_INTERVAL_MS, RETRIES));
    }

    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(PARTITIONS).replicas(1).build();
    }
}
