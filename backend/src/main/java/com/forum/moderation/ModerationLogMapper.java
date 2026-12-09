package com.forum.moderation;

import com.forum.user.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ModerationLogMapper {

    private final UserMapper userMapper;

    public ModerationLogResponse toResponse(ModerationLog log) {
        if (log == null) {
            return null;
        }
        return ModerationLogResponse.builder()
            .id(log.getId())
            .actor(userMapper.toPublicResponse(log.getActor()))
            .action(log.getAction())
            .targetType(log.getTargetType())
            .targetId(log.getTargetId())
            .reason(log.getReason())
            .createdAt(log.getCreatedAt())
            .build();
    }
}
