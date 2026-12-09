package com.forum.comment;

import com.forum.shared.event.EventPublisher;
import com.forum.shared.event.EventAction;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.error.ValidationException;
import com.forum.shared.event.CommentEvent;
import com.forum.shared.util.HtmlSanitizer;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadStatus;
import com.forum.thread.ThreadPolicy;
import com.forum.thread.ThreadDetailCache;
import com.forum.thread.ThreadRepository;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class CommentService {
    private final CommentRepository commentRepository;
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final CommentMapper commentMapper;
    private final ThreadPolicy threadPolicy;
    private final EventPublisher eventPublisher;
    private final ThreadDetailCache threadDetailCache;

    @Transactional(readOnly = true)
    public Page<CommentResponse> getCommentsByThread(Long threadId, Pageable pageable, Long userId) {
        log.debug("Fetching comments by thread: threadId={}", threadId);

        threadPolicy.requireReadableThread(threadId, userId);

        boolean isStaff = threadPolicy.isStaff(userId);
        Page<Comment> comments = commentRepository.findVisibleCommentsByThread(
            threadId,
            userId,
            isStaff,
            pageable
        );

        List<Long> parentIds = comments.getContent().stream()
            .map(Comment::getId)
            .toList();

        Map<Long, List<Comment>> repliesByParent = parentIds.isEmpty()
            ? Map.of()
            : commentRepository.findVisibleRepliesByParentCommentIds(parentIds, userId, isStaff)
                .stream()
                .collect(Collectors.groupingBy(c -> c.getParentComment().getId()));

        return comments.map(comment -> {
            List<Comment> replies = repliesByParent.getOrDefault(comment.getId(), List.of());
            return commentMapper.toResponse(comment).toBuilder()
                .replies(commentMapper.toResponseList(replies))
                .build();
        });
    }

    @Transactional(readOnly = true)
    public Page<CommentResponse> getHiddenComments(Pageable pageable) {
        return commentRepository.findByVisibleFalseAndDeletedFalse(pageable)
            .map(commentMapper::toResponse);
    }

    /** Evicts the thread feed too: its cards show the comment count, which this call changes. */
    @CacheEvict(value = {"threadFeed", "topicsList"}, allEntries = true)
    public CommentResponse createComment(Long threadId, CommentCreateRequest request, Long userId) {
        log.info("Creating comment: threadId={}, userId={}", threadId, userId);

        ForumThread thread = threadPolicy.requireReadableThread(threadId, userId);
        threadPolicy.requireWritableThread(thread, userId);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Comment comment = new Comment();
        String body = HtmlSanitizer.sanitize(request.body());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("comment.body.notBlank");
        }
        comment.setBody(body);
        comment.setThread(thread);
        comment.setCreatedBy(user);
        comment.setDeleted(false);
        comment.setVisible(true);

        if (request.parentCommentId() != null) {
            Comment parentComment = commentRepository.findById(request.parentCommentId())
                .orElseThrow(() -> new ResourceNotFoundException("Parent comment not found"));

            if (!parentComment.getThread().getId().equals(threadId)) {
                throw new ValidationException("comment.parent.wrongThread");
            }
            if (parentComment.getParentComment() != null) {
                throw new ValidationException("comment.reply.nestedNotAllowed");
            }
            if (Boolean.TRUE.equals(parentComment.getDeleted())) {
                throw new ValidationException("comment.parent.deleted");
            }
            if (Boolean.FALSE.equals(parentComment.getVisible())) {
                threadPolicy.requireOwnerOrStaff(
                    parentComment.getCreatedBy().getId(), userId, "error.access.denied");
            }

            comment.setParentComment(parentComment);
        }

        Comment saved = commentRepository.save(comment);

        threadRepository.incrementCommentCount(threadId);
        topicRepository.incrementCommentCount(thread.getTopic().getId());
        threadDetailCache.evictAfterCommit(threadId);

        // Notification will be handled by Kafka listener
        eventPublisher.publish(new CommentEvent(saved.getId(), EventAction.CREATED, userId));

        log.info("Comment created successfully: id={}", saved.getId());
        return commentMapper.toResponse(saved);
    }

    public CommentResponse updateComment(Long id, String body, Long userId) {
        log.info("Updating comment: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            throw new ResourceNotFoundException("Comment not found");
        }

        ForumThread thread = threadPolicy.requireReadableThread(comment.getThread().getId(), userId);
        threadPolicy.requireWritableThread(thread, userId);
        threadPolicy.requireMayEdit(comment.getCreatedBy(), userId);

        String sanitizedBody = HtmlSanitizer.sanitize(body);
        if (HtmlSanitizer.isBlankContent(sanitizedBody)) {
            throw new ValidationException("comment.body.notBlank");
        }
        comment.setBody(sanitizedBody);
        Comment updated = commentRepository.saveAndFlush(comment);

        eventPublisher.publish(new CommentEvent(id, EventAction.UPDATED, userId));

        log.info("Comment updated successfully: id={}", id);
        return commentMapper.toResponse(updated);
    }

    @CacheEvict(value = {"threadFeed", "topicsList"}, allEntries = true)
    public void deleteComment(Long id, Long userId) {
        log.info("Deleting comment: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        threadPolicy.requireMayDelete(comment.getCreatedBy(), userId);

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            return;
        }

        comment.setDeleted(true);
        commentRepository.save(comment);

        ForumThread thread = comment.getThread();
        // Deleting a thread already subtracted its live comments from the topic; subtracting again would drift it.
        if (thread.getStatus() != ThreadStatus.DELETED) {
            threadRepository.decrementCommentCount(thread.getId());
            topicRepository.decrementCommentCount(thread.getTopic().getId());
        }
        threadDetailCache.evictAfterCommit(thread.getId());

        eventPublisher.publish(new CommentEvent(id, EventAction.DELETED, userId));

        log.info("Comment deleted successfully: id={}", id);
    }

    public CommentResponse toggleCommentVisibility(Long id, Long userId) {
        log.info("Toggling comment visibility: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            throw new ResourceNotFoundException("Comment not found");
        }

        Long ownerId = comment.getCreatedBy().getId();
        if (Boolean.TRUE.equals(comment.getVisible())) {
            threadPolicy.requireMayHide(comment.getCreatedBy(), userId);
            comment.setVisible(false);
            comment.setHiddenByRole(threadPolicy.hiderRole(ownerId, userId));
        } else {
            threadPolicy.requireMayUnhide(comment.getHiddenByRole(), comment.getCreatedBy(), userId);
            comment.setVisible(true);
            comment.setHiddenByRole(null);
        }
        Comment updated = commentRepository.save(comment);

        EventAction action = updated.getVisible() ? EventAction.UNHIDDEN : EventAction.HIDDEN;
        eventPublisher.publish(new CommentEvent(id, action, userId));

        log.info("Comment visibility toggled: id={}, visible={}", id, updated.getVisible());
        return commentMapper.toResponse(updated);
    }
}
