package com.forum.service.impl;

import com.forum.dto.request.CommentCreateRequest;
import com.forum.dto.response.CommentResponse;
import com.forum.entity.Comment;
import com.forum.entity.Thread;
import com.forum.entity.User;
import com.forum.exception.ForbiddenException;
import com.forum.exception.ResourceNotFoundException;
import com.forum.exception.ValidationException;
import com.forum.repository.CommentRepository;
import com.forum.repository.ThreadRepository;
import com.forum.repository.TopicRepository;
import com.forum.repository.UserRepository;
import com.forum.security.ThreadAuthorizationHelper;
import com.forum.service.CommentService;
import com.forum.service.NotificationService;
import com.forum.service.mapper.CommentMapper;
import com.forum.util.HtmlSanitizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
public class CommentServiceImpl implements CommentService {
    private final CommentRepository commentRepository;
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final CommentMapper commentMapper;
    private final ThreadAuthorizationHelper threadAuthorizationHelper;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public Page<CommentResponse> getCommentsByThread(Long threadId, Pageable pageable, Long userId) {
        log.debug("Fetching comments by thread: threadId={}", threadId);

        threadAuthorizationHelper.requireReadableThread(threadId, userId);

        boolean isAdmin = threadAuthorizationHelper.isAdmin(userId);
        Page<Comment> comments = commentRepository.findVisibleCommentsByThread(
            threadId,
            userId,
            isAdmin,
            pageable
        );

        List<Long> parentIds = comments.getContent().stream()
            .map(Comment::getId)
            .toList();

        Map<Long, List<Comment>> repliesByParent = parentIds.isEmpty()
            ? Map.of()
            : commentRepository.findVisibleRepliesByParentCommentIds(parentIds, userId, isAdmin)
                .stream()
                .collect(Collectors.groupingBy(c -> c.getParentComment().getId()));

        return comments.map(comment -> {
            CommentResponse response = commentMapper.toResponse(comment);
            List<Comment> replies = repliesByParent.getOrDefault(comment.getId(), List.of());
            response.setReplies(commentMapper.toResponseList(replies));
            return response;
        });
    }

    @Override
    public CommentResponse createComment(Long threadId, CommentCreateRequest request, Long userId) {
        log.info("Creating comment: threadId={}, userId={}", threadId, userId);

        Thread thread = threadAuthorizationHelper.requireReadableThread(threadId, userId);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Comment comment = new Comment();
        String body = HtmlSanitizer.sanitize(request.getBody());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("comment.body.notBlank");
        }
        comment.setBody(body);
        comment.setThread(thread);
        comment.setCreatedBy(user);
        comment.setDeleted(false);
        comment.setVisible(true);

        if (request.getParentCommentId() != null) {
            Comment parentComment = commentRepository.findById(request.getParentCommentId())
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
            if (Boolean.FALSE.equals(parentComment.getVisible())
                && !parentComment.getCreatedBy().getId().equals(userId)
                && !threadAuthorizationHelper.isAdmin(userId)) {
                throw new ForbiddenException("error.access.denied");
            }

            comment.setParentComment(parentComment);
        }

        Comment saved = commentRepository.save(comment);

        threadRepository.incrementCommentCount(threadId);
        topicRepository.incrementCommentCount(thread.getTopic().getId());

        notificationService.notifyForNewComment(saved);

        log.info("Comment created successfully: id={}", saved.getId());
        return commentMapper.toResponse(saved);
    }

    @Override
    public CommentResponse updateComment(Long id, String body, Long userId) {
        log.info("Updating comment: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            throw new ResourceNotFoundException("Comment not found");
        }

        threadAuthorizationHelper.requireReadableThread(comment.getThread().getId(), userId);

        if (!comment.getCreatedBy().getId().equals(userId)
            && !threadAuthorizationHelper.isAdmin(userId)) {
            throw new ForbiddenException("error.access.denied");
        }

        String sanitizedBody = HtmlSanitizer.sanitize(body);
        if (HtmlSanitizer.isBlankContent(sanitizedBody)) {
            throw new ValidationException("comment.body.notBlank");
        }
        comment.setBody(sanitizedBody);
        Comment updated = commentRepository.save(comment);

        log.info("Comment updated successfully: id={}", id);
        return commentMapper.toResponse(updated);
    }

    @Override
    public void deleteComment(Long id, Long userId) {
        log.info("Deleting comment: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (!comment.getCreatedBy().getId().equals(userId)
            && !threadAuthorizationHelper.isAdmin(userId)) {
            throw new ForbiddenException("error.access.denied");
        }

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            return;
        }

        comment.setDeleted(true);
        commentRepository.save(comment);

        Thread thread = comment.getThread();
        threadRepository.decrementCommentCount(thread.getId());
        topicRepository.decrementCommentCount(thread.getTopic().getId());

        log.info("Comment deleted successfully: id={}", id);
    }

    @Override
    public CommentResponse toggleCommentVisibility(Long id, Long userId) {
        log.info("Toggling comment visibility: id={}, userId={}", id, userId);

        Comment comment = commentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Comment not found"));

        if (Boolean.TRUE.equals(comment.getDeleted())) {
            throw new ResourceNotFoundException("Comment not found");
        }

        boolean isOwner = comment.getCreatedBy().getId().equals(userId);
        boolean isAdmin = threadAuthorizationHelper.isAdmin(userId);

        if (!isOwner && !isAdmin) {
            throw new ForbiddenException("error.access.denied");
        }

        comment.setVisible(!comment.getVisible());
        Comment updated = commentRepository.save(comment);

        log.info("Comment visibility toggled: id={}, visible={}", id, updated.getVisible());
        return commentMapper.toResponse(updated);
    }
}
