package com.forum.admin;

import com.forum.auth.SessionService;
import com.forum.moderation.ModerationAction;
import com.forum.moderation.ModerationLogService;
import com.forum.moderation.ModerationTargetType;
import com.forum.shared.error.DuplicateResourceException;
import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.user.User;
import com.forum.user.UserMapper;
import com.forum.user.UserRepository;
import com.forum.user.UserResponse;
import com.forum.user.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
class AdminUserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ModerationLogService moderationLogService;
    private final SessionService sessionService;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public Page<UserResponse> listUsers(UserRole role, String keyword, Pageable pageable) {
        return userRepository.searchUsers(role, keyword, pageable)
            .map(userMapper::toPrivateResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(Long id) {
        User user = findActive(id);
        return userMapper.toPrivateResponse(user);
    }

    public UserResponse updateRole(Long id, AdminUpdateUserRoleRequest request, Long actorId) {
        if (id.equals(actorId)) {
            throw new ForbiddenException("admin.cannotChangeOwnRole");
        }

        User user = findActive(id);

        UserRole previousRole = user.getRole();
        UserRole newRole = request.role();
        if (previousRole == UserRole.ADMIN && newRole != UserRole.ADMIN) {
            throw new ForbiddenException("admin.adminProtected");
        }
        user.setRole(newRole);
        User saved = userRepository.save(user);

        moderationLogService.log(
            actorId,
            ModerationAction.CHANGE_USER_ROLE,
            ModerationTargetType.USER,
            id,
            "from=" + previousRole + ",to=" + request.role()
        );

        log.info("User role updated: userId={}, role={}", id, request.role());
        return userMapper.toPrivateResponse(saved);
    }

    public UserResponse toggleEnabled(Long id, AdminToggleUserEnabledRequest request, Long actorId) {
        if (id.equals(actorId)) {
            throw new ForbiddenException("admin.cannotDisableSelf");
        }

        User user = findActive(id);

        boolean enabled = Boolean.TRUE.equals(request.enabled());
        if (!enabled && user.getRole() == UserRole.ADMIN) {
            throw new ForbiddenException("admin.adminProtected");
        }
        user.setEnabled(enabled);
        if (enabled) {
            user.setDisabledBy(null);
            user.setDisabledAt(null);
            user.setEnableRequestedAt(null);
        } else {
            user.setDisabledBy(userRepository.getReferenceById(actorId));
            user.setDisabledAt(Instant.now());
            user.setEnableRequestedAt(null);
        }
        User saved = userRepository.save(user);
        if (!enabled) {
            sessionService.endAll(saved);
        }

        moderationLogService.log(
            actorId,
            enabled ? ModerationAction.ENABLE_USER : ModerationAction.DISABLE_USER,
            ModerationTargetType.USER,
            id,
            null
        );

        log.info("User enabled status updated: userId={}, enabled={}", id, enabled);
        return userMapper.toPrivateResponse(saved);
    }

    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    public UserResponse updateUser(Long id, AdminUpdateUserRequest request, Long actorId) {
        User user = findActive(id);

        String username = request.username().trim();
        String email = request.email().trim();
        if (userRepository.existsByUsernameAndIdNot(username, id)) {
            throw new DuplicateResourceException("register.username.exists");
        }
        if (userRepository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateResourceException("register.email.exists");
        }

        user.setUsername(username);
        user.setEmail(email);
        user.setFullname(request.fullname().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone());
        User saved = userRepository.save(user);

        moderationLogService.log(actorId, ModerationAction.UPDATE_USER, ModerationTargetType.USER, id, null);
        log.info("User updated by admin: userId={}", id);
        return userMapper.toPrivateResponse(saved);
    }

    /**
     * Deletes the account by anonymising it: threads, comments and the audit trail keep their foreign keys,
     * but the person's identity, credentials and sessions are gone and the row can no longer sign in.
     */
    @CacheEvict(value = {"threadFeed", "threadDetail"}, allEntries = true)
    public void deleteUser(Long id, Long actorId) {
        if (id.equals(actorId)) {
            throw new ForbiddenException("admin.cannotDeleteSelf");
        }
        User user = findActive(id);
        if (user.getRole() == UserRole.ADMIN) {
            throw new ForbiddenException("admin.adminProtected");
        }

        user.setUsername("deleted-" + id);
        user.setEmail("deleted-" + id + "@deleted.invalid");
        user.setFullname("Deleted user");
        user.setPhone(null);
        user.setAvatar(null);
        user.setGoogleId(null);
        user.setResetToken(null);
        user.setResetTokenExpiration(null);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiration(null);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setRole(UserRole.USER);
        user.setEnabled(false);
        user.setDeletedAt(Instant.now());
        user.setDisabledBy(null);
        user.setEnableRequestedAt(null);
        userRepository.save(user);
        sessionService.endAll(user);

        moderationLogService.log(actorId, ModerationAction.DELETE_USER, ModerationTargetType.USER, id, null);
        log.info("User deleted by admin: userId={}", id);
    }

    private User findActive(Long id) {
        return userRepository.findById(id)
            .filter(user -> user.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
