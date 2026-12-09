package com.forum.notification;

import com.forum.shared.event.CommentEvent;
import com.forum.shared.event.EnableRequested;
import com.forum.shared.event.EventAction;
import com.forum.shared.event.ThreadEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class NotificationEventListener {

    private final NotificationService notificationService;

    /** In-process and synchronous: the notification commits with the request that raised it. */
    @EventListener
    public void onEnableRequested(EnableRequested event) {
        notificationService.notifyEnableRequest(event.userId());
    }

    /** A new thread notifies the author's followers. Same retry/dead-letter behaviour as comments. */
    @KafkaListener(topics = "${app.kafka.topics.thread-events}", groupId = "notification-group")
    public void onThreadEvent(ThreadEvent event) {
        if (event.action() == EventAction.CREATED) {
            notificationService.notifyForNewThread(event.threadId());
        }
    }

    /** Only new comments notify. A failure is rethrown so the container retries, then dead-letters the record. */
    @KafkaListener(topics = "${app.kafka.topics.comment-events}", groupId = "notification-group")
    public void onCommentEvent(CommentEvent event) {
        if (event.action() == EventAction.CREATED) {
            notificationService.notifyForNewComment(event.commentId());
        }
    }
}
