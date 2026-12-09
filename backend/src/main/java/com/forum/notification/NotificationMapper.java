package com.forum.notification;

import com.forum.user.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class NotificationMapper {
    private final UserMapper userMapper;

    public NotificationResponse toResponse(Notification notification) {
        if (notification == null) {
            return null;
        }
        return NotificationResponse.builder()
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
