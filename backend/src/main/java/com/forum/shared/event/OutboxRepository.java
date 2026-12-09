package com.forum.shared.event;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /** SKIP LOCKED lets several backend replicas relay different rows instead of blocking on each other. */
    @Query(value = """
        select * from outbox_events
        where status = 'PENDING' and next_attempt_at <= :now
        order by id
        limit :batch
        for update skip locked
        """, nativeQuery = true)
    List<OutboxEvent> lockDue(@Param("now") Instant now, @Param("batch") int batch);

    @Modifying
    @Query("delete from OutboxEvent e where e.status = 'SENT' and e.sentAt < :cutoff")
    int deleteSentBefore(@Param("cutoff") Instant cutoff);
}
