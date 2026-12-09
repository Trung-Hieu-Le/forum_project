package com.forum.thread;

import com.forum.topic.TopicResponse;
import com.forum.user.UserMapper;
import com.forum.user.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ThreadMapper {

    private final UserMapper userMapper;

    public ThreadResponse toResponse(ForumThread thread) {
        if (thread == null) {
            return null;
        }

        UserResponse createdBy = userMapper.toPublicResponse(thread.getCreatedBy());

        TopicResponse topic = null;
        if (thread.getTopic() != null) {
            topic = TopicResponse.builder()
                .id(thread.getTopic().getId())
                .name(thread.getTopic().getName())
                .description(thread.getTopic().getDescription())
                .icon(thread.getTopic().getIcon())
                .threadCount(thread.getTopic().getThreadCount())
                .commentCount(thread.getTopic().getCommentCount())
                .build();
        }

        return ThreadResponse.builder()
            .id(thread.getId())
            .title(thread.getTitle())
            .body(thread.getBody())
            .createdBy(createdBy)
            .topic(topic)
            .visibility(thread.getVisibility().toString())
            .hiddenByRole(thread.getHiddenByRole() == null ? null : thread.getHiddenByRole().name())
            .status(thread.getStatus().name())
            .pinned(thread.getPinned())
            .commentCount(thread.getCommentCount())
            .viewCount(thread.getViewCount())
            .createdAt(thread.getCreatedAt())
            .updatedAt(thread.getUpdatedAt())
            .build();
    }
}
