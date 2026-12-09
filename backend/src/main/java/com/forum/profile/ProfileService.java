package com.forum.profile;

import com.forum.comment.CommentRepository;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.security.SecurityUtils;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import com.forum.user.User;
import com.forum.user.UserFollowRepository;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfileService {

    private final UserRepository userRepository;
    private final ThreadRepository threadRepository;
    private final CommentRepository commentRepository;
    private final UserFollowRepository followRepository;

    public ProfileResponse getProfile(Long userId, Long viewerId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        ProfileStatus status = statusOf(user);

        ProfileResponse.ProfileResponseBuilder profile = ProfileResponse.builder()
            .id(user.getId())
            .username(user.getUsername())
            .fullname(user.getFullname())
            .avatar(user.getAvatar())
            .status(status);

        if (status == ProfileStatus.ACTIVE || (status == ProfileStatus.DISABLED && isStaff(viewerId))) {
            profile
                .role(user.getRole())
                .joinedAt(user.getCreatedAt())
                .threadCount(threadRepository.countByCreatedByIdAndStatusInAndVisibility(
                    userId, ThreadStatus.LISTED, Visibility.PUBLIC))
                .commentCount(commentRepository.countPublicByAuthor(userId, ThreadStatus.LISTED, Visibility.PUBLIC))
                .followerCount(followRepository.countByFollowedId(userId))
                .followingCount(followRepository.countByFollowerId(userId))
                .followedByMe(followRepository.existsByFollowerIdAndFollowedId(viewerId, userId));
        }
        return profile.build();
    }

    /** Empty for a restricted profile (disabled or deleted), as the banner is all anyone but staff may see. */
    public Page<ProfileCommentResponse> getComments(Long userId, Long viewerId, Pageable pageable) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        ProfileStatus status = statusOf(user);
        if (status == ProfileStatus.DELETED || (status == ProfileStatus.DISABLED && !isStaff(viewerId))) {
            return Page.empty(pageable);
        }
        return commentRepository.findPublicByAuthor(userId, ThreadStatus.LISTED, Visibility.PUBLIC, pageable)
            .map(c -> ProfileCommentResponse.builder()
                .id(c.getId())
                .body(c.getBody())
                .createdAt(c.getCreatedAt())
                .threadId(c.getThread().getId())
                .threadTitle(c.getThread().getTitle())
                .build());
    }

    static ProfileStatus statusOf(User user) {
        if (user.isDeleted()) {
            return ProfileStatus.DELETED;
        }
        return Boolean.FALSE.equals(user.getEnabled()) ? ProfileStatus.DISABLED : ProfileStatus.ACTIVE;
    }

    /** The role comes from the authenticated principal; the database is only a fallback outside a request. */
    private boolean isStaff(Long userId) {
        String role = SecurityUtils.currentRoleName(userId);
        if (role != null) {
            return !UserRole.USER.name().equals(role);
        }
        return userRepository.findById(userId).map(u -> u.getRole() != UserRole.USER).orElse(false);
    }
}
