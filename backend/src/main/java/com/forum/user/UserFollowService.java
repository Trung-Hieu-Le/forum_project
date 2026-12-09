package com.forum.user;

import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.error.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Following people. Idempotent; you cannot follow yourself or an account that is disabled or deleted. */
@Service
@RequiredArgsConstructor
@Transactional
class UserFollowService {

    private final UserFollowRepository followRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public void follow(Long targetId, Long userId) {
        if (targetId.equals(userId)) {
            throw new ValidationException("follow.user.self");
        }
        User target = userRepository.findById(targetId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (target.isDeleted() || Boolean.FALSE.equals(target.getEnabled())) {
            throw new ValidationException("follow.user.unavailable");
        }
        followRepository.follow(userId, targetId);
    }

    public void unfollow(Long targetId, Long userId) {
        followRepository.unfollow(userId, targetId);
    }

    @Transactional(readOnly = true)
    public boolean isFollowed(Long targetId, Long userId) {
        return followRepository.existsByFollowerIdAndFollowedId(userId, targetId);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Long userId, Pageable pageable) {
        return followRepository.findFollowedUsers(userId, pageable).map(userMapper::toPublicResponse);
    }
}
