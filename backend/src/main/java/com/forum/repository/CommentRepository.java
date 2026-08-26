package com.forum.repository;

import com.forum.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.thread.id = :threadId
          AND c.deleted = false
          AND c.parentComment IS NULL
          AND (c.visible = true OR c.createdBy.id = :userId OR :isAdmin = true)
        """)
    Page<Comment> findVisibleCommentsByThread(
        @Param("threadId") Long threadId,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"createdBy"})
    Page<Comment> findByThreadIdAndDeletedFalseAndParentCommentIsNull(Long threadId, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.parentComment.id = :parentId
          AND c.deleted = false
          AND (c.visible = true OR c.createdBy.id = :userId OR :isAdmin = true)
        """)
    List<Comment> findVisibleRepliesByParentCommentId(
        @Param("parentId") Long parentId,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin
    );

    @EntityGraph(attributePaths = {"createdBy", "parentComment"})
    @Query("""
        SELECT c FROM Comment c
        WHERE c.parentComment.id IN :parentIds
          AND c.deleted = false
          AND (c.visible = true OR c.createdBy.id = :userId OR :isAdmin = true)
        """)
    List<Comment> findVisibleRepliesByParentCommentIds(
        @Param("parentIds") List<Long> parentIds,
        @Param("userId") Long userId,
        @Param("isAdmin") boolean isAdmin
    );

    @EntityGraph(attributePaths = {"createdBy"})
    @Query("SELECT c FROM Comment c WHERE c.parentComment.id = :parentId AND c.deleted = false")
    List<Comment> findRepliesByParentCommentId(@Param("parentId") Long parentId);

    Long countByThreadIdAndDeletedFalse(Long threadId);

    void deleteByThreadId(Long threadId);
}
