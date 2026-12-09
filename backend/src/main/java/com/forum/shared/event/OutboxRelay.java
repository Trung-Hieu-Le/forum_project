package com.forum.shared.event;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Polls the outbox and sends due events to Kafka. A failed send is retried with exponential backoff and
 * parked as FAILED after {@value #MAX_ATTEMPTS} attempts (kept for inspection, never silently dropped).
 * Delivery is at-least-once, so consumers must be idempotent.
 * <p>
 * The broker call never runs inside a database transaction: a slow or unreachable Kafka would otherwise hold
 * row locks and a pooled connection for up to {@code BATCH_SIZE x SEND_TIMEOUT} seconds. Instead a short
 * transaction <em>leases</em> the due rows (pushes their next attempt into the future), the sends happen
 * outside any transaction, and each outcome is recorded in its own short transaction. A relay that crashes
 * mid-send leaves its rows leased; they become due again when the lease runs out.
 */
@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    static final int MAX_ATTEMPTS = 10;
    private static final int BATCH_SIZE = 50;
    private static final long SEND_TIMEOUT_SECONDS = 10;
    /** Longer than a full batch of timed-out sends, so a live relay never loses its lease mid-batch. */
    private static final Duration LEASE = Duration.ofSeconds(BATCH_SIZE * SEND_TIMEOUT_SECONDS + 60);

    private static final Map<String, Class<?>> TYPES = Map.of(
        ThreadEvent.class.getSimpleName(), ThreadEvent.class,
        CommentEvent.class.getSimpleName(), CommentEvent.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, Object> kafka;
    private final JsonMapper json;
    private final TransactionTemplate tx;

    public OutboxRelay(OutboxRepository outbox, KafkaTemplate<String, Object> kafka, JsonMapper json,
                       TransactionTemplate tx) {
        this.tx = tx;
        this.outbox = outbox;
        this.kafka = kafka;
        this.json = json;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void relayDueEvents() {
        Instant now = Instant.now();
        List<OutboxEvent> claimed = tx.execute(status -> {
            List<OutboxEvent> due = outbox.lockDue(now, BATCH_SIZE);
            due.forEach(event -> event.lease(now.plus(LEASE)));
            return due;
        });
        if (claimed == null) {
            return;
        }
        for (OutboxEvent event : claimed) {
            Exception failure = null;
            try {
                send(event);
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                failure = e;
            }
            record(event.getId(), failure);
        }
    }

    private void record(Long id, Exception failure) {
        tx.executeWithoutResult(status -> outbox.findById(id).ifPresent(event -> {
            if (failure == null) {
                event.markSent();
            } else {
                event.markFailed(failure.toString(), MAX_ATTEMPTS, Instant.now());
                log.warn("Outbox event {} not delivered (attempt {}): {}", id, event.getAttempts(), failure.toString());
            }
        }));
    }

    @Scheduled(cron = "0 23 3 * * *")
    @Transactional
    public void purgeDelivered() {
        int removed = outbox.deleteSentBefore(Instant.now().minus(Duration.ofDays(7)));
        log.info("Purged {} delivered outbox events", removed);
    }

    private void send(OutboxEvent event) throws Exception {
        Class<?> type = TYPES.get(event.getEventType());
        if (type == null) {
            throw new IllegalStateException("Unknown outbox event type " + event.getEventType());
        }
        Object payload = json.readValue(event.getPayload(), type);
        kafka.send(event.getTopic(), event.getEventKey(), payload).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
