package com.forum.thread;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ThreadRepository extends JpaRepository<ForumThread, Long> {

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    Page<ForumThread> findByStatusNot(ThreadStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    List<ForumThread> findByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM ForumThread t
        WHERE t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isStaff = true)
        ORDER BY t.pinned DESC
        """)
    Page<ForumThread> findVisibleThreads(
        @Param("statuses") Collection<ThreadStatus> statuses,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM ForumThread t
        WHERE t.topic.id = :topicId
          AND t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isStaff = true)
        ORDER BY t.pinned DESC
        """)
    Page<ForumThread> findVisibleThreadsByTopic(
        @Param("topicId") Long topicId,
        @Param("statuses") Collection<ThreadStatus> statuses,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM ForumThread t
        WHERE t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isStaff = true)
          AND (LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%')) ESCAPE '!')
        """)
    /** {@code keyword} must be passed through {@link ThreadQueryService#escapeLike}: {@code %} and {@code _} are literals. */
    Page<ForumThread> searchVisibleByKeyword(
        @Param("keyword") String keyword,
        @Param("statuses") Collection<ThreadStatus> statuses,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("SELECT t FROM ForumThread t WHERE t.id = :id")
    Optional<ForumThread> findByIdWithDetails(@Param("id") Long id);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM ForumThread t
        WHERE t.createdBy.id = :profileUserId
          AND t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :callerId OR :isStaff = true)
        """)
    Page<ForumThread> findVisibleThreadsByCreatedBy(
        @Param("profileUserId") Long profileUserId,
        @Param("statuses") Collection<ThreadStatus> statuses,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("callerId") Long callerId,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    @Transactional
    @Modifying
    @Query("UPDATE ForumThread t SET t.viewCount = t.viewCount + :views WHERE t.id = :id")
    void addViews(@Param("id") Long id, @Param("views") long views);

    @Modifying
    @Query("UPDATE ForumThread t SET t.commentCount = t.commentCount + 1 WHERE t.id = :id")
    void incrementCommentCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE ForumThread t SET t.commentCount = GREATEST(t.commentCount - 1, 0) WHERE t.id = :id")
    void decrementCommentCount(@Param("id") Long id);

    Long countByStatus(ThreadStatus status);

    /**
     * A locking read: InnoDB's plain reads use the transaction's snapshot and would miss a pin committed
     * while we waited for the topic lock, so the current pin must be read with FOR UPDATE.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ForumThread> findByTopicIdAndPinnedTrue(Long topicId);

    long countByCreatedByIdAndStatusInAndVisibility(Long userId, Collection<ThreadStatus> statuses, Visibility visibility);

    boolean existsByTopicId(Long topicId);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM ForumThread t
        WHERE (:status IS NULL OR t.status = :status)
          AND (:visibility IS NULL OR t.visibility = :visibility)
        """)
    Page<ForumThread> findForAdmin(
        @Param("status") ThreadStatus status,
        @Param("visibility") Visibility visibility,
        Pageable pageable
    );
}
