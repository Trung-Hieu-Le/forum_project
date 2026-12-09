package com.forum.comment;

import com.forum.user.UserResponse;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import lombok.Builder;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record CommentResponse(
    Long id,
    String body,
    UserResponse createdBy,
    Instant createdAt,
    Instant updatedAt,
    Boolean visible,
    /** Role of the staff member who hid the comment; absent when the author hid it or it is visible. */
    String hiddenByRole,
    List<CommentResponse> replies
) {}
