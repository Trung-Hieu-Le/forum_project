package com.forum.thread;

import com.forum.topic.TopicResponse;
import com.forum.user.UserResponse;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import lombok.Builder;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record ThreadResponse(
    Long id,
    String title,
    String body,
    UserResponse createdBy,
    TopicResponse topic,
    String visibility,
    /** Role of the staff member who hid the thread; absent when the author hid it or it is visible. */
    String hiddenByRole,
    String status,
    Boolean pinned,
    Long commentCount,
    Long viewCount,
    Instant createdAt,
    Instant updatedAt
) {}
