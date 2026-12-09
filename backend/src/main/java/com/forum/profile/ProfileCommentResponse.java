package com.forum.profile;

import lombok.Builder;

import java.time.Instant;

@Builder(toBuilder = true)
public record ProfileCommentResponse(
    Long id,
    String body,
    Instant createdAt,
    Long threadId,
    String threadTitle
) {}
