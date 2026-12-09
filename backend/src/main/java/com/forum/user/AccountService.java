package com.forum.user;

import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.TooManyRequestsException;
import com.forum.shared.event.EnableRequested;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * The signed-in user's own disabled state. A disabled account is read-only (see {@code DisabledAccountFilter});
 * who disabled it decides the way out: self-disabled users enable themselves, admin-disabled users appeal.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {

    static final Duration ENABLE_REQUEST_COOLDOWN = Duration.ofHours(24);

    private final UserService userService;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;

    public UserResponse disable() {
        User user = userService.getCurrentUserEntity();
        if (user.getRole() == UserRole.ADMIN) {
            throw new ForbiddenException("account.admin.cannotDisable");
        }
        if (!Boolean.FALSE.equals(user.getEnabled())) {
            user.setEnabled(false);
            user.setDisabledBy(user);
            user.setDisabledAt(Instant.now());
            user.setEnableRequestedAt(null);
        }
        return userMapper.toPrivateResponse(userRepository.save(user));
    }

    /** Only for a self-disabled account; one an admin disabled must be enabled by an admin. */
    public UserResponse enable() {
        User user = userService.getCurrentUserEntity();
        if (Boolean.FALSE.equals(user.getEnabled())) {
            if (!user.isSelfDisabled()) {
                throw new ForbiddenException("account.enable.byAdminOnly");
            }
            user.setEnabled(true);
            user.setDisabledBy(null);
            user.setDisabledAt(null);
        }
        return userMapper.toPrivateResponse(userRepository.save(user));
    }

    /** One pending request per user, and a new one only after the cooldown. */
    public UserResponse requestEnable() {
        User user = userService.getCurrentUserEntity();
        if (!Boolean.FALSE.equals(user.getEnabled()) || user.isSelfDisabled()) {
            throw new ForbiddenException("account.enableRequest.notNeeded");
        }
        Instant now = Instant.now();
        Instant last = user.getEnableRequestedAt();
        if (last != null && last.plus(ENABLE_REQUEST_COOLDOWN).isAfter(now)) {
            throw new TooManyRequestsException("account.enableRequest.tooSoon");
        }
        user.setEnableRequestedAt(now);
        User saved = userRepository.save(user);
        events.publishEvent(new EnableRequested(saved.getId()));
        return userMapper.toPrivateResponse(saved);
    }
}
