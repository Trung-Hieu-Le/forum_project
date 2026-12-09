package com.forum.thread;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ThreadCreateRequest(
    @NotBlank(message = "{thread.title.notBlank}")
    @Size(min = ForumThread.TITLE_MIN, max = ForumThread.TITLE_MAX, message = "{thread.title.size}")
    String title,
    @NotBlank(message = "{thread.body.notBlank}")
    @Size(min = ForumThread.BODY_MIN, max = ForumThread.BODY_MAX, message = "{thread.body.size}")
    String body,
    @NotNull(message = "{thread.topicId.notNull}")
    Long topicId,
    Visibility visibility
) {
    public ThreadCreateRequest {
        if (visibility == null) {
            visibility = Visibility.PUBLIC;
        }
    }
}
