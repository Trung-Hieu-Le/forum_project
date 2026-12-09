package com.forum.moderation;

import com.forum.user.UserResponse;

import java.time.Instant;
import lombok.Builder;

@Builder(toBuilder = true)
public record ModerationLogResponse(
    Long id,
    UserResponse actor,
    ModerationAction action,
    ModerationTargetType targetType,
    Long targetId,
    String reason,
    Instant createdAt
) {}
