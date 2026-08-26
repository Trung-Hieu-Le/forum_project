package com.forum.security;

import com.forum.entity.Thread;
import com.forum.enums.ThreadStatus;
import com.forum.enums.UserRole;
import com.forum.enums.Visibility;
import com.forum.exception.ForbiddenException;
import com.forum.exception.ResourceNotFoundException;
import com.forum.repository.ThreadRepository;
import com.forum.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ThreadAuthorizationHelper {

    private final ThreadRepository threadRepository;
    private final UserRepository userRepository;

    public Thread requireReadableThread(Long threadId, Long userId) {
        Thread thread = threadRepository.findByIdWithDetails(threadId)
            .orElseThrow(() -> new ResourceNotFoundException("Thread not found"));

        if (thread.getStatus() == ThreadStatus.DELETED) {
            throw new ResourceNotFoundException("Thread not found");
        }

        if (thread.getVisibility() == Visibility.PRIVATE
            && !thread.getCreatedBy().getId().equals(userId)
            && !isAdmin(userId)) {
            throw new ForbiddenException("error.access.denied");
        }

        return thread;
    }

    public void requireOwnerOrAdmin(Thread thread, Long userId, String message) {
        if (!thread.getCreatedBy().getId().equals(userId) && !isAdmin(userId)) {
            throw new ForbiddenException(message);
        }
    }

    public void requireActiveThread(Thread thread) {
        if (thread.getStatus() == ThreadStatus.DELETED) {
            throw new ResourceNotFoundException("Thread not found");
        }
    }

    public boolean isAdmin(Long userId) {
        if (UserDetailsServiceImpl.isCurrentUserAdmin(userId)) {
            return true;
        }
        return userRepository.findById(userId)
            .map(user -> user.getRole() == UserRole.ADMIN)
            .orElse(false);
    }
}
