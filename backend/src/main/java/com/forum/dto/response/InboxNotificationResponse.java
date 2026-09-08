package com.forum.dto.response;

import com.forum.enums.InboxNotificationKind;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InboxNotificationResponse {
    private Long id;
    private InboxNotificationKind kind;
    private String message;
    private Long threadId;
    private String threadTitle;
    private Long commentId;
    private Boolean read;
    private LocalDateTime createdAt;
    private UserResponse actor;
}
