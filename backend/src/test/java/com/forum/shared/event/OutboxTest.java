package com.forum.shared.event;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxTest extends IntegrationTestBase {

    @Autowired EventPublisher publisher;
    @Autowired OutboxRepository outbox;
    @Autowired TransactionTemplate tx;
    @Autowired JsonMapper json;

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);

    @BeforeEach
    void clean() {
        outbox.deleteAll();
    }

    private OutboxRelay relay() {
        return new OutboxRelay(outbox, kafka, json, tx);
    }

    @Test
    void eventIsStoredInTheCallersTransactionOrNotAtAll() {
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            publisher.publish(new ThreadEvent(1L, EventAction.CREATED, 9L));
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(outbox.count()).isZero();

        tx.executeWithoutResult(s -> publisher.publish(new ThreadEvent(1L, EventAction.CREATED, 9L)));
        assertThat(outbox.findAll()).singleElement()
            .satisfies(e -> {
                assertThat(e.getStatus()).isEqualTo(OutboxStatus.PENDING);
                assertThat(e.getEventKey()).isEqualTo("1");
                assertThat(e.getPayload()).contains("\"action\":\"CREATED\"");
            });
    }

    @Test
    void publishingWithoutATransactionIsRejected() {
        assertThatThrownBy(() -> publisher.publish(new CommentEvent(1L, EventAction.CREATED, 9L)))
            .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    void relaySendsDueEventsAndMarksThemSent() {
        tx.executeWithoutResult(s -> publisher.publish(new CommentEvent(5L, EventAction.CREATED, 9L)));
        when(kafka.send(any(String.class), any(String.class), any())).thenReturn(CompletableFuture.completedFuture(null));

        tx.executeWithoutResult(s -> relay().relayDueEvents());

        verify(kafka).send(eq("forum.comment-events"), eq("5"), eq(new CommentEvent(5L, EventAction.CREATED, 9L)));
        assertThat(outbox.findAll()).singleElement().satisfies(e -> {
            assertThat(e.getStatus()).isEqualTo(OutboxStatus.SENT);
            assertThat(e.getSentAt()).isNotNull();
        });
    }

    @Test
    void failedSendIsRetriedLaterNotLost() {
        tx.executeWithoutResult(s -> publisher.publish(new ThreadEvent(2L, EventAction.UPDATED, 9L)));
        when(kafka.send(any(String.class), any(String.class), any()))
            .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        tx.executeWithoutResult(s -> relay().relayDueEvents());

        OutboxEvent event = outbox.findAll().getFirst();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getAttempts()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isAfter(Instant.now());
        assertThat(event.getLastError()).contains("broker down");
    }

    @Test
    void eventIsParkedAsFailedAfterTheLastAttempt() {
        OutboxEvent event = new OutboxEvent("t", "k", "ThreadEvent", "{}");
        for (int i = 0; i < OutboxRelay.MAX_ATTEMPTS; i++) {
            event.markFailed("boom", OutboxRelay.MAX_ATTEMPTS, Instant.now());
        }
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
    }

    @Test
    void brokerIsCalledOutsideAnyDatabaseTransaction() {
        tx.executeWithoutResult(s -> publisher.publish(new CommentEvent(6L, EventAction.CREATED, 9L)));
        java.util.concurrent.atomic.AtomicBoolean inTransaction = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(kafka.send(any(String.class), any(String.class), any())).thenAnswer(call -> {
            inTransaction.set(org.springframework.transaction.support.TransactionSynchronizationManager
                .isActualTransactionActive());
            return CompletableFuture.completedFuture(null);
        });

        relay().relayDueEvents();

        assertThat(inTransaction).isFalse();
        assertThat(outbox.findAll()).singleElement().satisfies(e -> assertThat(e.getStatus()).isEqualTo(OutboxStatus.SENT));
    }

    @Test
    void eventLeasedByOneRelayIsNotDueForAnother() {
        tx.executeWithoutResult(s -> publisher.publish(new CommentEvent(7L, EventAction.CREATED, 9L)));
        tx.executeWithoutResult(s -> outbox.findAll().forEach(e -> e.lease(Instant.now().plusSeconds(300))));

        java.util.List<OutboxEvent> due = tx.execute(s -> outbox.lockDue(Instant.now(), 10));
        assertThat(due).isEmpty();
    }
}
