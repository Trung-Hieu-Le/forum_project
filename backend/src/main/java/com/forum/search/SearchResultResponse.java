package com.forum.search;

import java.time.Instant;

public record SearchResultResponse(
    String type,
    Long threadId,
    Long commentId,
    String title,
    String body,
    String authorUsername,
    String topicName,
    Instant createdAt
) {}
