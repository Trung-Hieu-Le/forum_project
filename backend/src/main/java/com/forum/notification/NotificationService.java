package com.forum.notification;

import com.forum.comment.Comment;
import com.forum.comment.CommentRepository;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.i18n.MessageUtil;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadFollowRepository;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import com.forum.user.User;
import com.forum.user.UserFollowRepository;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
class NotificationService {
    private static final String USER_QUEUE = "/queue/notifications";

    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ThreadRepository threadRepository;
    private final ThreadFollowRepository threadFollowRepository;
    private final UserFollowRepository userFollowRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final MessageUtil messageUtil;
    private final SimpMessagingTemplate messagingTemplate;
    private final CacheManager cacheManager;

    public void notifyForNewComment(Long commentId) {
        // Load inside the transaction so lazy associations (createdBy, thread, parent) stay attached
        commentRepository.findById(commentId).ifPresentOrElse(
            this::notifyForNewComment,
            () -> log.warn("Comment {} not found for notification", commentId)
        );
    }

    public void notifyForNewComment(Comment comment) {
        User actor = comment.getCreatedBy();
        ForumThread thread = comment.getThread();
        Comment parent = comment.getParentComment();

        Set<Long> notified = new HashSet<>();
        if (parent != null) {
            notified.add(parent.getCreatedBy().getId());
            if (mayRead(thread, parent.getCreatedBy())) createIfNotSelf(
                parent.getCreatedBy(),
                actor,
                NotificationKind.COMMENT_REPLY,
                messageUtil.getMessage("notification.commentReply", new Object[]{actor.getUsername()}),
                thread.getId(),
                thread.getTitle(),
                comment.getId()
            );
        } else {
            notified.add(thread.getCreatedBy().getId());
            if (mayRead(thread, thread.getCreatedBy())) createIfNotSelf(
                thread.getCreatedBy(),
                actor,
                NotificationKind.THREAD_COMMENT,
                messageUtil.getMessage("notification.threadComment", new Object[]{actor.getUsername()}),
                thread.getId(),
                thread.getTitle(),
                comment.getId()
            );
        }
        // A reply also counts the thread owner as covered only when they are the replied-to author (above).
        notifyThreadFollowers(comment, notified);
    }

    /**
     * New thread: tells the author's followers. Only for a public, listed thread, so nothing private leaks.
     * Followers go through in batches so a popular author does not load every follower at once.
     */
    public void notifyForNewThread(Long threadId) {
        ForumThread thread = threadRepository.findByIdWithDetails(threadId).orElse(null);
        if (thread == null || !thread.getStatus().isListed() || thread.getVisibility() != Visibility.PUBLIC) {
            return;
        }
        User author = thread.getCreatedBy();
        String message = messageUtil.getMessage("notification.followedUserPost", new Object[]{author.getUsername()});
        forEachBatch(
            page -> userFollowRepository.findNotifiableFollowerIds(author.getId(), page),
            recipients -> recipients.forEach(recipient -> createIfNotSelf(
                recipient, author, NotificationKind.FOLLOWED_USER_POST, message,
                thread.getId(), thread.getTitle(), null))
        );
    }

    /**
     * Followers of the thread get one notification per comment, and none if they already get one as the
     * thread owner or the replied-to author (reply > owner > follow). The actor is never notified.
     */
    private void notifyThreadFollowers(Comment comment, Set<Long> alreadyNotified) {
        ForumThread thread = comment.getThread();
        User actor = comment.getCreatedBy();
        boolean publicThread = thread.getVisibility() == Visibility.PUBLIC;
        Set<Long> skip = new HashSet<>(alreadyNotified);
        skip.add(actor.getId());
        String message = messageUtil.getMessage("notification.followedThreadComment", new Object[]{actor.getUsername()});
        forEachBatch(
            page -> threadFollowRepository.findNotifiableFollowerIds(thread.getId(), publicThread, page),
            recipients -> recipients.stream()
                .filter(recipient -> !skip.contains(recipient.getId()))
                .forEach(recipient -> createIfNotSelf(
                    recipient, actor, NotificationKind.FOLLOWED_THREAD_COMMENT, message,
                    thread.getId(), thread.getTitle(), comment.getId()))
        );
    }

    private static final int FOLLOWER_BATCH = 500;

    private void forEachBatch(Function<PageRequest, Slice<Long>> ids, Consumer<List<User>> handle) {
        int pageNumber = 0;
        Slice<Long> page;
        do {
            page = ids.apply(PageRequest.of(pageNumber++, FOLLOWER_BATCH));
            if (page.hasContent()) {
                handle.accept(userRepository.findAllById(page.getContent()));
            }
        } while (page.hasNext());
    }

    /** Tells the admin who disabled the user (or the first admin when unknown, e.g. disabled before V9). */
    public void notifyEnableRequest(Long requesterId) {
        User requester = userRepository.findById(requesterId).orElse(null);
        if (requester == null) {
            return;
        }
        User admin = requester.getDisabledBy() != null && requester.getDisabledBy().getRole() == UserRole.ADMIN
            ? requester.getDisabledBy()
            : userRepository.findFirstByRoleAndDeletedAtIsNullOrderByIdAsc(UserRole.ADMIN).orElse(null);
        createIfNotSelf(
            admin,
            requester,
            NotificationKind.ENABLE_REQUEST,
            messageUtil.getMessage("notification.enableRequest", new Object[]{requester.getUsername()}),
            null,
            null,
            null
        );
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getNotifications(Long recipientId, Pageable pageable) {
        return notificationRepository
            .findActiveByRecipient_IdOrderByCreatedAtDesc(recipientId, ThreadStatus.DELETED, pageable)
            .map(notificationMapper::toResponse);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "unreadCount", key = "#recipientId")
    public long unreadCount(Long recipientId) {
        return notificationRepository.countActiveUnreadByRecipient_Id(recipientId, ThreadStatus.DELETED);
    }

    @CacheEvict(value = "unreadCount", key = "#recipientId")
    public NotificationResponse markRead(Long notificationId, Long recipientId) {
        Notification notification = notificationRepository
            .findByIdAndRecipient_Id(notificationId, recipientId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notification.setRead(true);
        return notificationMapper.toResponse(notificationRepository.save(notification));
    }

    @CacheEvict(value = "unreadCount", key = "#recipientId")
    public int markAllRead(Long recipientId) {
        return notificationRepository.markAllRead(recipientId, ThreadStatus.DELETED);
    }

    private void createIfNotSelf(
        User recipient,
        User actor,
        NotificationKind kind,
        String message,
        Long threadId,
        String threadTitle,
        Long commentId
    ) {
        if (recipient == null || actor == null || recipient.getId().equals(actor.getId())) {
            return;
        }

        if (alreadyNotified(recipient, actor, kind, threadId, commentId)) {
            return;
        }

        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setActor(actor);
        notification.setKind(kind);
        notification.setMessage(message);
        notification.setThreadId(threadId);
        notification.setThreadTitle(threadTitle);
        notification.setCommentId(commentId);
        notification.setRead(false);

        Notification saved = notificationRepository.save(notification);
        NotificationResponse dto = notificationMapper.toResponse(saved);
        pushAfterCommit(recipient.getId(), recipient.getUsername(), dto);
    }

    /** A private thread's title must not reach someone who can no longer open it: only its owner and staff. */
    private static boolean mayRead(ForumThread thread, User recipient) {
        return thread.getVisibility() == Visibility.PUBLIC
            || thread.getCreatedBy().getId().equals(recipient.getId())
            || recipient.getRole().isStaff();
    }

    /**
     * No new notification while an unread one of the same kind from the same actor about the same thread is
     * waiting, and none twice for one comment (events are delivered at least once).
     */
    private boolean alreadyNotified(User recipient, User actor, NotificationKind kind, Long threadId, Long commentId) {
        if (commentId != null
            && notificationRepository.existsByRecipient_IdAndKindAndCommentId(recipient.getId(), kind, commentId)) {
            return true;
        }
        return threadId != null && notificationRepository
            .existsByRecipient_IdAndActor_IdAndKindAndThreadIdAndReadFalse(
                recipient.getId(), actor.getId(), kind, threadId);
    }

    private void evictUnreadCache(Long recipientId) {
        Cache cache = cacheManager.getCache("unreadCount");
        if (cache != null) {
            cache.evict(recipientId);
        }
    }

    private void pushAfterCommit(Long recipientId, String username, NotificationResponse dto) {
        Runnable send = () -> {
            evictUnreadCache(recipientId);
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
            public void afterCommit() {
                send.run();
            }
        });
    }
}
