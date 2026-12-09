package com.forum.shared.event;

/** Published when a user's login sessions were revoked (logout, password change, ban). */
public record UserSessionsEnded(Long userId) {}
