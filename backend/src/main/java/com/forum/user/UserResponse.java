package com.forum.user;
import lombok.Builder;

import java.time.Instant;

@Builder(toBuilder = true)
public record UserResponse(
    Long id,
    String username,
    String email,
    String fullname,
    String phone,
    String avatar,
    UserRole role,
    Boolean enabled,
    Boolean emailVerified,
    String preferredLanguage,
    Boolean selfDisabled,
    Instant enableRequestedAt
) {}
