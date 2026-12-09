package com.forum.thread;

import com.forum.shared.security.SecurityUtils;
import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ThreadPolicy {

    private final ThreadRepository threadRepository;
    private final UserRepository userRepository;

    public ForumThread requireReadableThread(Long threadId, Long userId) {
        ForumThread thread = threadRepository.findByIdWithDetails(threadId)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        if (thread.getStatus() == ThreadStatus.DELETED) {
            throw new ResourceNotFoundException("Thread not found");
        }

        if (thread.getVisibility() == Visibility.PRIVATE
            && !thread.getCreatedBy().getId().equals(userId)
            && !isStaff(userId)) {
            throw new ForbiddenException("error.access.denied");
        }

        return thread;
    }

    public void requireOwnerOrStaff(ForumThread thread, Long userId, String message) {
        requireOwnerOrStaff(thread.getCreatedBy().getId(), userId, message);
    }

    public void requireOwnerOrStaff(Long ownerId, Long userId, String message) {
        if (!ownerId.equals(userId) && !isStaff(userId)) {
            throw new ForbiddenException(message);
        }
    }

    public void requireActiveThread(ForumThread thread) {
        if (thread.getStatus() == ThreadStatus.DELETED) {
            throw new ResourceNotFoundException("Thread not found");
        }
    }

    /** Rejects writes (new comments, edits) on a thread that is not ACTIVE. Staff may still act on locked threads. */
    public void requireWritableThread(ForumThread thread, Long userId) {
        requireActiveThread(thread);
        if (thread.getStatus() != ThreadStatus.ACTIVE && !isStaff(userId)) {
            throw new ForbiddenException("thread.locked");
        }
    }

    /**
     * Who may hide content: its author, or staff whose role is at least the author's. A moderator cannot hide
     * an admin's content (an admin may hide a moderator's).
     */
    public void requireMayHide(User owner, Long actorId) {
        requireNotOutranked(owner, actorId, "moderation.cannotHideHigherRole");
    }

    /** Same rule for deleting: the author, or staff whose role is at least the author's. */
    public void requireMayDelete(User owner, Long actorId) {
        requireNotOutranked(owner, actorId, "moderation.cannotDeleteHigherRole");
    }

    /** Same rule for editing or changing the state (lock, archive) of someone else's content. */
    public void requireMayEdit(User owner, Long actorId) {
        requireNotOutranked(owner, actorId, "moderation.cannotEditHigherRole");
    }

    private void requireNotOutranked(User owner, Long actorId, String outrankedMessage) {
        if (owner.getId().equals(actorId)) {
            return;
        }
        if (!isStaff(actorId)) {
            throw new ForbiddenException("error.access.denied");
        }
        UserRole actorRole = roleOf(actorId);
        if (actorRole == null || !actorRole.atLeast(owner.getRole())) {
            throw new ForbiddenException(outrankedMessage);
        }
    }

    /**
     * The value to store in {@code hiddenByRole} when {@code actorId} hides content owned by {@code ownerId}:
     * the actor's staff role, or null when the author hides their own content.
     */
    public UserRole hiderRole(Long ownerId, Long actorId) {
        if (ownerId.equals(actorId)) {
            return null;
        }
        UserRole role = roleOf(actorId);
        return role == UserRole.USER ? null : role;
    }

    /**
     * Who may make hidden content visible again. Content hidden by its author can be restored by the author
     * or staff whose role is at least the author's. Content hidden by staff needs an equal or higher role: a moderator cannot undo an
     * admin, and the author cannot undo either.
     */
    public void requireMayUnhide(UserRole hiddenByRole, User owner, Long actorId) {
        if (hiddenByRole == null) {
            requireNotOutranked(owner, actorId, "moderation.cannotShowHigherRole");
            return;
        }
        UserRole actorRole = roleOf(actorId);
        if (actorRole == null || !actorRole.atLeast(hiddenByRole)) {
            throw new ForbiddenException("moderation.hiddenByStaff");
        }
    }

    private UserRole roleOf(Long userId) {
        String current = SecurityUtils.currentRoleName(userId);
        if (current != null) {
            return UserRole.valueOf(current);
        }
        return userRepository.findById(userId).map(User::getRole).orElse(null);
    }

    public boolean isStaff(Long userId) {
        UserRole role = roleOf(userId);
        return role != null && role.isStaff();
    }
}
