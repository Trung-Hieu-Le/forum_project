package com.forum.thread;

import com.forum.shared.error.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Following a thread: idempotent, and only for threads the user can read. */
@Service
@RequiredArgsConstructor
@Transactional
class ThreadFollowService {

    private final ThreadFollowRepository followRepository;
    private final ThreadPolicy threadPolicy;
    private final ThreadMapper threadMapper;

    public void follow(Long threadId, Long userId) {
        ForumThread thread = threadPolicy.requireReadableThread(threadId, userId);
        if (!thread.getStatus().isListed() && !threadPolicy.isStaff(userId)) {
            throw new ResourceNotFoundException("Thread not found");
        }
        followRepository.follow(userId, threadId);
    }

    public void unfollow(Long threadId, Long userId) {
        followRepository.unfollow(userId, threadId);
    }

    @Transactional(readOnly = true)
    public boolean isFollowed(Long threadId, Long userId) {
        return followRepository.existsByFollowerIdAndThreadId(userId, threadId);
    }

    @Transactional(readOnly = true)
    public Page<ThreadResponse> list(Long userId, Pageable pageable) {
        return followRepository.findFollowedThreads(
            userId, ThreadStatus.LISTED, Visibility.PUBLIC, threadPolicy.isStaff(userId), pageable
        ).map(threadMapper::toResponse);
    }
}
