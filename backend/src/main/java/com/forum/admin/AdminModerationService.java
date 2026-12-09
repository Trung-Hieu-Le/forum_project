package com.forum.admin;

import com.forum.comment.CommentResponse;
import com.forum.comment.CommentService;
import com.forum.moderation.ModerationAction;
import com.forum.moderation.ModerationLogMapper;
import com.forum.moderation.ModerationLogRepository;
import com.forum.moderation.ModerationLogResponse;
import com.forum.moderation.ModerationLogService;
import com.forum.moderation.ModerationTargetType;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.error.ValidationException;
import com.forum.shared.event.EventPublisher;
import com.forum.shared.event.EventAction;
import com.forum.shared.event.ThreadEvent;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadMapper;
import com.forum.thread.ThreadPolicy;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadResponse;
import com.forum.thread.ThreadService;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
class AdminModerationService {

    private final ThreadRepository threadRepository;
    private final ThreadMapper threadMapper;
    private final ThreadService threadService;
    private final ThreadPolicy threadPolicy;
    private final CommentService commentService;
    private final ModerationLogService moderationLogService;
    private final ModerationLogRepository moderationLogRepository;
    private final ModerationLogMapper moderationLogMapper;
    private final EventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public Page<ThreadResponse> listThreads(ThreadStatus status, Visibility visibility, Pageable pageable) {
        return threadRepository.findForAdmin(status, visibility, pageable)
            .map(threadMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<CommentResponse> listHiddenComments(Pageable pageable) {
        return commentService.getHiddenComments(pageable);
    }

    public ThreadResponse toggleThreadVisibility(Long id, Long actorId) {
        ThreadResponse updated = threadService.toggleThreadVisibility(id, actorId);
        ModerationAction action = "PRIVATE".equals(updated.visibility())
            ? ModerationAction.HIDE_THREAD
            : ModerationAction.SHOW_THREAD;
        moderationLogService.log(actorId, action, ModerationTargetType.THREAD, id, null);
        return updated;
    }

    public void deleteThread(Long id, Long actorId) {
        threadService.deleteThread(id, actorId);
        moderationLogService.log(actorId, ModerationAction.DELETE_THREAD, ModerationTargetType.THREAD, id, null);
    }

    public ThreadService.PinResult setPinned(Long id, boolean pinned, Long actorId) {
        ThreadService.PinResult result = threadService.setPinned(id, pinned);
        moderationLogService.log(
            actorId,
            pinned ? ModerationAction.PIN_THREAD : ModerationAction.UNPIN_THREAD,
            ModerationTargetType.THREAD,
            id,
            result.replacedThreadId() == null ? null : "replaced=" + result.replacedThreadId()
        );
        return result;
    }

    @CacheEvict(value = {"threadFeed", "threadDetail", "topicsList"}, allEntries = true)
    public ThreadResponse updateThreadStatus(Long id, AdminUpdateThreadStatusRequest request, Long actorId) {
        ForumThread thread = threadRepository.findByIdWithDetails(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        ThreadStatus newStatus = request.status();
        if (newStatus == null) {
            throw new ValidationException("admin.thread.status.invalid");
        }

        if (newStatus == ThreadStatus.DELETED) {
            ThreadResponse snapshot = threadMapper.toResponse(thread);
            deleteThread(id, actorId);
            return snapshot;
        }

        ThreadStatus previous = thread.getStatus();
        threadPolicy.requireMayEdit(thread.getCreatedBy(), actorId);
        if (previous == ThreadStatus.DELETED) {
            // Deleting decremented the topic's thread count; leaving DELETED would need the matching increment
            // and a comment-count recount, so a deleted thread is treated as gone (as everywhere else).
            throw new ResourceNotFoundException("Thread not found");
        }
        thread.setStatus(newStatus);
        thread.dropPinIfNotPinnable();
        ForumThread saved = threadRepository.save(thread);

        ModerationAction action = auditActionFor(previous, newStatus);
        moderationLogService.log(
            actorId,
            action,
            ModerationTargetType.THREAD,
            id,
            "from=" + previous + ",to=" + newStatus
        );
        eventPublisher.publish(new ThreadEvent(id, EventAction.UPDATED, actorId));
        return threadMapper.toResponse(saved);
    }


    public CommentResponse toggleCommentVisibility(Long id, Long actorId) {
        CommentResponse updated = commentService.toggleCommentVisibility(id, actorId);
        ModerationAction action = Boolean.TRUE.equals(updated.visible())
            ? ModerationAction.SHOW_COMMENT
            : ModerationAction.HIDE_COMMENT;
        moderationLogService.log(actorId, action, ModerationTargetType.COMMENT, id, null);
        return updated;
    }

    public void deleteComment(Long id, Long actorId) {
        commentService.deleteComment(id, actorId);
        moderationLogService.log(actorId, ModerationAction.DELETE_COMMENT, ModerationTargetType.COMMENT, id, null);
    }

    @Transactional(readOnly = true)
    public Page<ModerationLogResponse> listLogs(Long actorId, ModerationTargetType targetType, Pageable pageable) {
        if (actorId != null) {
            return moderationLogRepository.findByActor_Id(actorId, pageable)
                .map(moderationLogMapper::toResponse);
        }
        if (targetType != null) {
            return moderationLogRepository.findByTargetType(targetType, pageable)
                .map(moderationLogMapper::toResponse);
        }
        return moderationLogRepository.findAllByOrderByCreatedAtDesc(pageable)
            .map(moderationLogMapper::toResponse);
    }

    /** The audit action for moving a thread from {@code previous} to {@code target}. */
    private static ModerationAction auditActionFor(ThreadStatus previous, ThreadStatus target) {
        return switch (target) {
            case LOCKED -> ModerationAction.LOCK_THREAD;
            case ACTIVE -> previous == ThreadStatus.LOCKED ? ModerationAction.UNLOCK_THREAD : ModerationAction.SHOW_THREAD;
            case ARCHIVED -> ModerationAction.ARCHIVE_THREAD;
            case DELETED -> ModerationAction.DELETE_THREAD;
        };
    }
}
