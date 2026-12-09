package com.forum.notification;

import com.forum.thread.ThreadStatus;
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
interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** An unread notification of this kind from this actor about this thread already waits for the recipient. */
    boolean existsByRecipient_IdAndActor_IdAndKindAndThreadIdAndReadFalse(
        Long recipientId, Long actorId, NotificationKind kind, Long threadId);

    /** The event for this comment was already turned into a notification (at-least-once redelivery). */
    boolean existsByRecipient_IdAndKindAndCommentId(Long recipientId, NotificationKind kind, Long commentId);

    @EntityGraph(attributePaths = {"actor"})
    @Query("""
        SELECT n FROM Notification n
        WHERE n.recipient.id = :recipientId
          AND (n.threadId IS NULL OR EXISTS (
            SELECT 1 FROM ForumThread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          ))
        ORDER BY n.createdAt DESC
        """)
    Page<Notification> findActiveByRecipient_IdOrderByCreatedAtDesc(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus,
        Pageable pageable
    );

    @Query("""
        SELECT COUNT(n) FROM Notification n
        WHERE n.recipient.id = :recipientId
          AND n.read = false
          AND (n.threadId IS NULL OR EXISTS (
            SELECT 1 FROM ForumThread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          ))
        """)
    long countActiveUnreadByRecipient_Id(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus
    );

    Optional<Notification> findByIdAndRecipient_Id(Long id, Long recipientId);

    @Modifying
    @Query("""
        UPDATE Notification n SET n.read = true
        WHERE n.recipient.id = :recipientId AND n.read = false
          AND (n.threadId IS NULL OR EXISTS (
            SELECT 1 FROM ForumThread t
            WHERE t.id = n.threadId AND t.status <> :deletedStatus
          ))
        """)
    int markAllRead(
        @Param("recipientId") Long recipientId,
        @Param("deletedStatus") ThreadStatus deletedStatus
    );
}
