package com.forum.thread;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;

@Repository
public interface ThreadFollowRepository extends JpaRepository<ThreadFollow, ThreadFollowId> {

    boolean existsByFollowerIdAndThreadId(Long followerId, Long threadId);

    /** Idempotent: following twice (or two requests racing) is not an error. */
    @Transactional
    @Modifying
    @Query(value = "INSERT IGNORE INTO thread_follows (follower_id, thread_id) VALUES (:followerId, :threadId)",
        nativeQuery = true)
    void follow(@Param("followerId") Long followerId, @Param("threadId") Long threadId);

    @Transactional
    @Modifying
    @Query("DELETE FROM ThreadFollow f WHERE f.followerId = :followerId AND f.threadId = :threadId")
    void unfollow(@Param("followerId") Long followerId, @Param("threadId") Long threadId);

    /** Followed threads the user may still read, newest follow first. */
    @Query(value = """
        SELECT t FROM ForumThread t JOIN FETCH t.createdBy JOIN FETCH t.topic
        JOIN ThreadFollow f ON f.threadId = t.id
        WHERE f.followerId = :userId
          AND t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isStaff = true)
        ORDER BY f.createdAt DESC
        """,
        countQuery = """
        SELECT COUNT(t) FROM ForumThread t JOIN ThreadFollow f ON f.threadId = t.id
        WHERE f.followerId = :userId
          AND t.status IN :statuses
          AND (t.visibility = :publicVisibility OR t.createdBy.id = :userId OR :isStaff = true)
        """)
    Page<ForumThread> findFollowedThreads(
        @Param("userId") Long userId,
        @Param("statuses") Collection<ThreadStatus> statuses,
        @Param("publicVisibility") Visibility publicVisibility,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    /**
     * Followers to notify about a new comment: enabled, not deleted, and (for a private thread) staff only,
     * since an ordinary follower can no longer read it. Ordered by id so batches page stably.
     */
    @Query("""
        SELECT f.followerId FROM ThreadFollow f, User u
        WHERE f.threadId = :threadId AND u.id = f.followerId
          AND u.enabled = true AND u.deletedAt IS NULL
          AND (:publicThread = true OR u.role <> com.forum.user.UserRole.USER)
        ORDER BY f.followerId
        """)
    Slice<Long> findNotifiableFollowerIds(
        @Param("threadId") Long threadId,
        @Param("publicThread") boolean publicThread,
        Pageable pageable
    );
}
