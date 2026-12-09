package com.forum.thread;

import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.error.ValidationException;
import com.forum.shared.event.EventPublisher;
import com.forum.shared.event.EventAction;
import com.forum.shared.event.ThreadEvent;
import com.forum.shared.util.HtmlSanitizer;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ThreadService {
    private final ThreadRepository threadRepository;
    private final TopicRepository topicRepository;
    private final UserRepository userRepository;
    private final ThreadMapper threadMapper;
    private final ThreadPolicy threadPolicy;
    private final EventPublisher eventPublisher;

    @CacheEvict(value = {"threadFeed", "topicsList"}, allEntries = true)
    public ThreadResponse createThread(ThreadCreateRequest request, Long userId) {
        log.info("Creating thread for user: userId={}", userId);

        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Topic topic = topicRepository.findById(request.topicId())
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        ForumThread thread = new ForumThread();
        thread.setTitle(request.title().trim());
        String body = HtmlSanitizer.sanitize(request.body());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("thread.body.notBlank");
        }
        thread.setBody(body);
        thread.setCreatedBy(user);
        thread.setTopic(topic);
        thread.setVisibility(request.visibility());
        thread.setStatus(ThreadStatus.ACTIVE);
        thread.setCommentCount(0L);
        thread.setViewCount(0L);

        ForumThread saved = threadRepository.save(thread);
        topicRepository.incrementThreadCount(topic.getId());

        eventPublisher.publish(new ThreadEvent(saved.getId(), EventAction.CREATED, userId));

        log.info("Thread created successfully: id={}", saved.getId());
        return threadMapper.toResponse(saved);
    }

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    public ThreadResponse updateThread(Long id, ThreadUpdateRequest request, Long userId) {
        log.info("Updating thread: id={}, userId={}", id, userId);

        ForumThread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadPolicy.requireWritableThread(thread, userId);
        threadPolicy.requireMayEdit(thread.getCreatedBy(), userId);

        thread.setTitle(request.title().trim());
        String body = HtmlSanitizer.sanitize(request.body());
        if (HtmlSanitizer.isBlankContent(body)) {
            throw new ValidationException("thread.body.notBlank");
        }
        thread.setBody(body);
        applyVisibility(thread, request.visibility(), userId);

        ForumThread updated = threadRepository.saveAndFlush(thread);
        
        eventPublisher.publish(new ThreadEvent(id, EventAction.UPDATED, userId));
        
        log.info("Thread updated successfully: id={}", id);
        return threadMapper.toResponse(updated);
    }

    @CacheEvict(value = {"threadFeed", "threadDetail", "topicsList"}, allEntries = true)
    public void deleteThread(Long id, Long userId) {
        log.info("Deleting thread: id={}, userId={}", id, userId);

        ForumThread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadPolicy.requireMayDelete(thread.getCreatedBy(), userId);

        if (thread.getStatus() == ThreadStatus.DELETED) {
            return;
        }

        thread.setStatus(ThreadStatus.DELETED);
        thread.dropPinIfNotPinnable();
        threadRepository.save(thread);
        topicRepository.decrementThreadCount(thread.getTopic().getId());
        // The thread's live comments leave the topic's total with it (they are no longer reachable).
        long liveComments = thread.getCommentCount() == null ? 0 : thread.getCommentCount();
        if (liveComments > 0) {
            topicRepository.decrementCommentCountBy(thread.getTopic().getId(), (int) liveComments);
        }

        eventPublisher.publish(new ThreadEvent(id, EventAction.DELETED, userId));

        log.info("Thread deleted successfully: id={}", id);
    }

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    public ThreadResponse toggleThreadVisibility(Long id, Long userId) {
        log.info("Toggling thread visibility: id={}, userId={}", id, userId);

        ForumThread thread = threadRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        threadPolicy.requireActiveThread(thread);

        applyVisibility(thread,
            thread.getVisibility() == Visibility.PUBLIC ? Visibility.PRIVATE : Visibility.PUBLIC,
            userId);

        ForumThread updated = threadRepository.save(thread);
        
        EventAction action = updated.getVisibility() == Visibility.PRIVATE ? EventAction.HIDDEN : EventAction.UNHIDDEN;
        eventPublisher.publish(new ThreadEvent(id, action, userId));
        
        log.info("Thread visibility toggled: id={}, visibility={}", id, updated.getVisibility());
        return threadMapper.toResponse(updated);
    }


    /**
     * Single place where a thread's visibility changes (edit form and toggle), so a staff hide cannot be
     * undone through the other path. Records who hid it; see {@link ThreadPolicy#requireMayUnhide}.
     */
    private void applyVisibility(ForumThread thread, Visibility target, Long actorId) {
        if (thread.getVisibility() == target) {
            return;
        }
        Long ownerId = thread.getCreatedBy().getId();
        if (target == Visibility.PRIVATE) {
            threadPolicy.requireMayHide(thread.getCreatedBy(), actorId);
            thread.setHiddenByRole(threadPolicy.hiderRole(ownerId, actorId));
        } else {
            threadPolicy.requireMayUnhide(thread.getHiddenByRole(), thread.getCreatedBy(), actorId);
            thread.setHiddenByRole(null);
        }
        thread.setVisibility(target);
        thread.dropPinIfNotPinnable();
    }

    /** What a pin change did: the thread, and the one it displaced (the topic keeps a single pin). */
    public record PinResult(ThreadResponse thread, Long replacedThreadId) {}

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    public PinResult setPinned(Long id, boolean pinned) {
        ForumThread thread = threadRepository.findByIdWithDetails(id)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));
        threadPolicy.requireActiveThread(thread);

        // One pin change at a time per topic: the topic row is the lock, so two moderators pinning
        // different threads queue up instead of one hitting the unique index.
        topicRepository.findByIdForUpdate(thread.getTopic().getId())
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        Long replaced = null;
        if (pinned) {
            if (!thread.getStatus().isListed() || thread.getVisibility() != Visibility.PUBLIC) {
                throw new ValidationException("thread.pin.notPinnable");
            }
            replaced = threadRepository.findByTopicIdAndPinnedTrue(thread.getTopic().getId())
                .filter(other -> !other.getId().equals(id))
                .map(other -> {
                    other.setPinned(false);
                    // Flushed before the new pin so the unique index never sees two pins in one topic.
                    threadRepository.saveAndFlush(other);
                    return other.getId();
                })
                .orElse(null);
        }
        thread.setPinned(pinned);
        ForumThread saved = threadRepository.save(thread);
        return new PinResult(threadMapper.toResponse(saved), replaced);
    }
}
