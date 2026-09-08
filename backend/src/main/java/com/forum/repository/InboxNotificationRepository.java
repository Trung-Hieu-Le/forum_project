package com.forum.repository;

import com.forum.entity.InboxNotification;
import com.forum.enums.ThreadStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InboxNotificationRepository extends JpaRepository<InboxNotification, Long> {

    @EntityGraph(attributePaths = {"actor"})
    @Query("""
        SELECT n FROM InboxNotification n
        WHERE n.recipient.id = :recipientId
          AND EXISTS (
            SELECT 1 FROM Thread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          )
        ORDER BY n.createdAt DESC
        """)
    Page<InboxNotification> findActiveByRecipient_IdOrderByCreatedAtDesc(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus,
        Pageable pageable
    );

    @Query("""
        SELECT COUNT(n) FROM InboxNotification n
        WHERE n.recipient.id = :recipientId
          AND n.read = false
          AND EXISTS (
            SELECT 1 FROM Thread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          )
        """)
    long countActiveUnreadByRecipient_Id(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus
    );

    Optional<InboxNotification> findByIdAndRecipient_Id(Long id, Long recipientId);

    @Modifying
    @Query("""
        UPDATE InboxNotification n SET n.read = true
        WHERE n.recipient.id = :recipientId AND n.read = false
          AND EXISTS (
            SELECT 1 FROM Thread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          )
        """)
    int markAllRead(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus
    );
}
