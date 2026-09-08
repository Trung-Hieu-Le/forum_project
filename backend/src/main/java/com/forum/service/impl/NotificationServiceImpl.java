package com.forum.service.impl;

import com.forum.dto.response.InboxNotificationResponse;
import com.forum.entity.Comment;
import com.forum.entity.InboxNotification;
import com.forum.entity.Thread;
import com.forum.entity.User;
import com.forum.enums.InboxNotificationKind;
import com.forum.enums.ThreadStatus;
import com.forum.exception.ResourceNotFoundException;
import com.forum.repository.InboxNotificationRepository;
import com.forum.service.NotificationService;
import com.forum.service.mapper.InboxNotificationMapper;
import com.forum.util.MessageUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class NotificationServiceImpl implements NotificationService {
    private static final String USER_QUEUE = "/queue/notifications";

    private final InboxNotificationRepository inboxNotificationRepository;
    private final InboxNotificationMapper inboxNotificationMapper;
    private final MessageUtil messageUtil;
    private final SimpMessagingTemplate messagingTemplate;

    @Override
    public void notifyForNewComment(Comment comment) {
        User actor = comment.getCreatedBy();
        Thread thread = comment.getThread();
        Comment parent = comment.getParentComment();

        if (parent != null) {
            createIfNotSelf(
                parent.getCreatedBy(),
                actor,
                InboxNotificationKind.COMMENT_REPLY,
                messageUtil.getMessage("notification.commentReply", new Object[]{actor.getUsername()}),
                thread.getId(),
                thread.getTitle(),
                comment.getId()
            );
        }

        if (parent == null) {
            createIfNotSelf(
                thread.getCreatedBy(),
                actor,
                InboxNotificationKind.THREAD_COMMENT,
                messageUtil.getMessage("notification.threadComment", new Object[]{actor.getUsername()}),
                thread.getId(),
                thread.getTitle(),
                comment.getId()
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InboxNotificationResponse> getNotifications(Long recipientId, Pageable pageable) {
        return inboxNotificationRepository
            .findActiveByRecipient_IdOrderByCreatedAtDesc(recipientId, ThreadStatus.DELETED, pageable)
            .map(inboxNotificationMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount(Long recipientId) {
        return inboxNotificationRepository.countActiveUnreadByRecipient_Id(recipientId, ThreadStatus.DELETED);
    }

    @Override
    public InboxNotificationResponse markRead(Long notificationId, Long recipientId) {
        InboxNotification notification = inboxNotificationRepository
            .findByIdAndRecipient_Id(notificationId, recipientId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notification.setRead(true);
        return inboxNotificationMapper.toResponse(inboxNotificationRepository.save(notification));
    }

    @Override
    public int markAllRead(Long recipientId) {
        return inboxNotificationRepository.markAllRead(recipientId, ThreadStatus.DELETED);
    }

    private void createIfNotSelf(
        User recipient,
        User actor,
        InboxNotificationKind kind,
        String message,
        Long threadId,
        String threadTitle,
        Long commentId
    ) {
        if (recipient == null || actor == null || recipient.getId().equals(actor.getId())) {
            return;
        }

        InboxNotification notification = new InboxNotification();
        notification.setRecipient(recipient);
        notification.setActor(actor);
        notification.setKind(kind);
        notification.setMessage(message);
        notification.setThreadId(threadId);
        notification.setThreadTitle(threadTitle);
        notification.setCommentId(commentId);
        notification.setRead(false);

        InboxNotification saved = inboxNotificationRepository.save(notification);
        InboxNotificationResponse dto = inboxNotificationMapper.toResponse(saved);
        String username = recipient.getUsername();
        pushAfterCommit(username, dto);
    }

    private void pushAfterCommit(String username, InboxNotificationResponse dto) {
        Runnable send = () -> {
            try {
                messagingTemplate.convertAndSendToUser(username, USER_QUEUE, dto);
            } catch (Exception e) {
                log.warn("Failed to push notification to user {}: {}", username, e.getMessage());
            }
        };

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            send.run();
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send.run();
            }
        });
    }
}
