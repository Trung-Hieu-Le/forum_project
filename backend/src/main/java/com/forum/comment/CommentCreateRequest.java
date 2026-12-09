package com.forum.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentCreateRequest(
    @NotBlank(message = "{comment.body.notBlank}")
    @Size(min = Comment.BODY_MIN, max = Comment.BODY_MAX, message = "{comment.body.size}")
    String body,
    Long parentCommentId
) {}
