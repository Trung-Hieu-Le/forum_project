package com.forum.service;

import com.forum.dto.response.InboxNotificationResponse;
import com.forum.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {
    void notifyForNewComment(Comment comment);

    Page<InboxNotificationResponse> getNotifications(Long recipientId, Pageable pageable);

    long unreadCount(Long recipientId);

    InboxNotificationResponse markRead(Long notificationId, Long recipientId);

    int markAllRead(Long recipientId);
}
