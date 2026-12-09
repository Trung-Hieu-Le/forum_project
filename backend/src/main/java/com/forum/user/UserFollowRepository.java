package com.forum.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface UserFollowRepository extends JpaRepository<UserFollow, UserFollowId> {

    boolean existsByFollowerIdAndFollowedId(Long followerId, Long followedId);

    long countByFollowedId(Long followedId);

    long countByFollowerId(Long followerId);

    @Transactional
    @Modifying
    @Query(value = "INSERT IGNORE INTO user_follows (follower_id, followed_id) VALUES (:followerId, :followedId)",
        nativeQuery = true)
    void follow(@Param("followerId") Long followerId, @Param("followedId") Long followedId);

    @Transactional
    @Modifying
    @Query("DELETE FROM UserFollow f WHERE f.followerId = :followerId AND f.followedId = :followedId")
    void unfollow(@Param("followerId") Long followerId, @Param("followedId") Long followedId);

    /** Accounts the user follows that still exist, newest follow first. */
    @Query(value = """
        SELECT u FROM User u, UserFollow f
        WHERE f.followedId = u.id AND f.followerId = :userId AND u.deletedAt IS NULL
        ORDER BY f.createdAt DESC
        """,
        countQuery = """
        SELECT COUNT(u) FROM User u, UserFollow f
        WHERE f.followedId = u.id AND f.followerId = :userId AND u.deletedAt IS NULL
        """)
    Page<User> findFollowedUsers(@Param("userId") Long userId, Pageable pageable);

    /** Followers to notify: enabled and not deleted. Ordered by id so batches page stably. */
    @Query("""
        SELECT f.followerId FROM UserFollow f, User u
        WHERE f.followedId = :userId AND u.id = f.followerId AND u.enabled = true AND u.deletedAt IS NULL
        ORDER BY f.followerId
        """)
    Slice<Long> findNotifiableFollowerIds(@Param("userId") Long userId, Pageable pageable);
}
