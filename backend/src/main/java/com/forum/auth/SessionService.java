package com.forum.auth;

import com.forum.shared.error.AuthException;
import com.forum.shared.error.InvalidTokenException;
import com.forum.shared.event.UserSessionsEnded;
import com.forum.user.User;
import com.forum.user.UserMapper;
import com.forum.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login sessions = a short-lived access JWT plus a rotating refresh token. */
@Service
public class SessionService {

    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokens;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;

    public SessionService(JwtUtil jwtUtil, RefreshTokenService refreshTokens, UserRepository userRepository,
                          UserMapper userMapper, ApplicationEventPublisher events) {
        this.jwtUtil = jwtUtil;
        this.refreshTokens = refreshTokens;
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.events = events;
    }

    @Transactional
    public AuthSession start(User user) {
        return toSession(user, refreshTokens.issue(user.getId()));
    }

    /** noRollbackFor: a rejected token must still commit its revocation (reuse -> family, disabled user -> all). */
    @Transactional(noRollbackFor = {InvalidTokenException.class, AuthException.class})
    public AuthSession refresh(String refreshToken) {
        RefreshTokenService.Issued next = refreshTokens.rotate(refreshToken);
        User user = userRepository.findById(next.userId())
            .orElseThrow(() -> new InvalidTokenException("refreshToken.invalid"));
        if (user.isDeleted()) {
            refreshTokens.revokeAll(user.getId());
            events.publishEvent(new UserSessionsEnded(user.getId()));
            throw new AuthException("auth.deleted");
        }
        return toSession(user, next);
    }

    /** Logout. Open sockets of the user are closed too; other devices simply reconnect. */
    @Transactional
    public void end(String refreshToken) {
        refreshTokens.revokeFamily(refreshToken)
            .ifPresent(userId -> events.publishEvent(new UserSessionsEnded(userId)));
    }

    /** Invalidates every access token (version bump) and every refresh token of the user. */
    @Transactional
    public void endAll(User user) {
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        refreshTokens.revokeAll(user.getId());
        events.publishEvent(new UserSessionsEnded(user.getId()));
    }

    private AuthSession toSession(User user, RefreshTokenService.Issued issued) {
        return new AuthSession(
            jwtUtil.generateToken(user.getId(), user.getTokenVersion()),
            issued.token(),
            userMapper.toPrivateResponse(user));
    }
}
