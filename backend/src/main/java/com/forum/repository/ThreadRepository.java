package com.forum.repository;

import com.forum.entity.Thread;
import com.forum.enums.ThreadStatus;
import com.forum.enums.Visibility;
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
public interface ThreadRepository extends JpaRepository<Thread, Long> {

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM Thread t
        WHERE t.status = :status
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isAdmin = true)
        """)
    Page<Thread> findVisibleThreads(
        @Param("status") ThreadStatus status,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    Page<Thread> findByStatus(ThreadStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM Thread t
        WHERE t.topic.id = :topicId
          AND t.status = :status
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isAdmin = true)
        """)
    Page<Thread> findVisibleThreadsByTopic(
        @Param("topicId") Long topicId,
        @Param("status") ThreadStatus status,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    Page<Thread> findByTopicIdAndStatus(Long topicId, ThreadStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM Thread t
        WHERE t.status = :status
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isAdmin = true)
          AND (LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """)
    Page<Thread> searchVisibleByKeyword(
        @Param("keyword") String keyword,
        @Param("status") ThreadStatus status,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("SELECT t FROM Thread t WHERE t.id = :id")
    Optional<Thread> findByIdWithDetails(@Param("id") Long id);

    Page<Thread> findByCreatedByIdAndStatus(Long userId, ThreadStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "topic"})
    @Query("""
        SELECT t FROM Thread t
        WHERE t.createdBy.id = :profileUserId
          AND t.status = :status
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :callerId OR :isAdmin = true)
        """)
    Page<Thread> findVisibleThreadsByCreatedBy(
        @Param("profileUserId") Long profileUserId,
        @Param("status") ThreadStatus status,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("callerId") Long callerId,
        @Param("isAdmin") boolean isAdmin,
        Pageable pageable
    );

    @Modifying
    @Query("UPDATE Thread t SET t.viewCount = t.viewCount + 1 WHERE t.id = :id")
    void incrementViewCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Thread t SET t.commentCount = t.commentCount + 1 WHERE t.id = :id")
    void incrementCommentCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Thread t SET t.commentCount = GREATEST(t.commentCount - 1, 0) WHERE t.id = :id")
    void decrementCommentCount(@Param("id") Long id);

    Long countByStatus(ThreadStatus status);
}
