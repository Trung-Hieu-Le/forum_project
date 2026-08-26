package com.forum.service.mapper;

import com.forum.dto.response.ThreadResponse;
import com.forum.dto.response.TopicResponse;
import com.forum.dto.response.UserResponse;
import com.forum.entity.Thread;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ThreadMapper {

    private final UserMapper userMapper;

    public ThreadResponse toResponse(Thread thread) {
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
            .commentCount(thread.getCommentCount())
            .viewCount(thread.getViewCount())
            .createdAt(thread.getCreatedAt())
            .updatedAt(thread.getUpdatedAt())
            .build();
    }
}
