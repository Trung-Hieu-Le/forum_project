package com.forum.comment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.thread.id = :threadId
          AND c.deleted = false
          AND c.parentComment IS NULL
          AND (c.visible = true OR c.createdBy.id = :userId OR :isStaff = true)
        """)
    Page<Comment> findVisibleCommentsByThread(
        @Param("threadId") Long threadId,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy"})
    Page<Comment> findByThreadIdAndDeletedFalseAndParentCommentIsNull(Long threadId, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.parentComment.id = :parentId
          AND c.deleted = false
          AND (c.visible = true OR c.createdBy.id = :userId OR :isStaff = true)
        """)
    List<Comment> findVisibleRepliesByParentCommentId(
        @Param("parentId") Long parentId,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff
    );

    @EntityGraph(attributePaths = {"createdBy", "parentComment"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.parentComment.id IN :parentIds
          AND c.deleted = false
          AND (c.visible = true OR c.createdBy.id = :userId OR :isStaff = true)
        """)
    List<Comment> findVisibleRepliesByParentCommentIds(
        @Param("parentIds") List<Long> parentIds,
        @Param("userId") Long userId,
        @Param("isStaff") boolean isStaff
    );

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("SELECT c FROM Comment c WHERE c.parentComment.id = :parentId AND c.deleted = false")
    List<Comment> findRepliesByParentCommentId(@Param("parentId") Long parentId);

    Long countByThreadIdAndDeletedFalse(Long threadId);

    void deleteByThreadId(Long threadId);

    @EntityGraph(attributePaths = {"createdBy", "thread"})
    Page<Comment> findByVisibleFalseAndDeletedFalse(Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "thread", "thread.topic", "thread.createdBy"})
    @Query("SELECT c FROM Comment c WHERE c.id = :id")
    Optional<Comment> findByIdWithSearchGraph(@Param("id") Long id);

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("SELECT c FROM Comment c WHERE c.thread.id = :threadId AND c.deleted = false")
    List<Comment> findActiveByThreadIdForSearch(@Param("threadId") Long threadId);

    long countByVisibleFalseAndDeletedFalse();

    /** A user's comments anyone may read: visible, not deleted, on a listed public thread. */
    @EntityGraph(attributePaths = {"thread"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.createdBy.id = :authorId
          AND c.deleted = false AND c.visible = true
          AND c.thread.status IN :statuses AND c.thread.visibility = :publicVisibility
        ORDER BY c.createdAt DESC
        """)
    Page<Comment> findPublicByAuthor(
        @Param("authorId") Long authorId,
        @Param("statuses") java.util.Collection<com.forum.thread.ThreadStatus> statuses,
        @Param("publicVisibility") com.forum.thread.Visibility publicVisibility,
        Pageable pageable
    );

    @Query("""
        SELECT COUNT(c) FROM Comment c
        WHERE c.createdBy.id = :authorId
          AND c.deleted = false AND c.visible = true
          AND c.thread.status IN :statuses AND c.thread.visibility = :publicVisibility
        """)
    long countPublicByAuthor(
        @Param("authorId") Long authorId,
        @Param("statuses") java.util.Collection<com.forum.thread.ThreadStatus> statuses,
        @Param("publicVisibility") com.forum.thread.Visibility publicVisibility
    );

    long countByDeletedFalse();
}
