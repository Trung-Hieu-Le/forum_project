package com.forum.service.mapper;

import com.forum.dto.response.InboxNotificationResponse;
import com.forum.entity.InboxNotification;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InboxNotificationMapper {
    private final UserMapper userMapper;

    public InboxNotificationResponse toResponse(InboxNotification notification) {
        if (notification == null) {
            return null;
        }
        return InboxNotificationResponse.builder()
            .id(notification.getId())
            .kind(notification.getKind())
            .message(notification.getMessage())
            .threadId(notification.getThreadId())
            .threadTitle(notification.getThreadTitle())
            .commentId(notification.getCommentId())
            .read(notification.getRead())
            .createdAt(notification.getCreatedAt())
            .actor(userMapper.toPublicResponse(notification.getActor()))
            .build();
    }
}
