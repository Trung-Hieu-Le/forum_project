package com.forum.notification;

import com.forum.user.UserResponse;

import java.time.Instant;
import lombok.Builder;

@Builder(toBuilder = true)
public record NotificationResponse(
    Long id,
    NotificationKind kind,
    String message,
    Long threadId,
    String threadTitle,
    Long commentId,
    Boolean read,
    Instant createdAt,
    UserResponse actor
) {}
