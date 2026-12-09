package com.forum.shared.event;

import com.forum.shared.config.AppProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Records a domain event in the outbox. It joins the caller's transaction, so the event exists if and only if
 * the change commits; {@link OutboxRelay} delivers it to Kafka afterwards.
 */
@Component
public class EventPublisher {

    private final OutboxRepository outbox;
    private final JsonMapper json;
    private final AppProperties.Kafka.Topics topics;

    public EventPublisher(OutboxRepository outbox, JsonMapper json, AppProperties properties) {
        this.outbox = outbox;
        this.json = json;
        this.topics = properties.kafka().topics();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(ThreadEvent event) {
        store(topics.threadEvents(), String.valueOf(event.threadId()), event);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(CommentEvent event) {
        store(topics.commentEvents(), String.valueOf(event.commentId()), event);
    }

    private void store(String topic, String key, Object event) {
        outbox.save(new OutboxEvent(topic, key, event.getClass().getSimpleName(), json.writeValueAsString(event)));
    }
}
