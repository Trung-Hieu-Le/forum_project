package com.forum.search;

import com.forum.shared.event.CommentEvent;
import com.forum.shared.event.ThreadEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Keeps Elasticsearch in step with thread/comment events. A failure is rethrown so the container retries
 * and finally routes the record to the dead-letter topic (see {@code KafkaConfig}); indexing is idempotent.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class SearchIndexListener {

    private final SearchIndexer searchIndexer;

    @KafkaListener(topics = "${app.kafka.topics.thread-events}", groupId = "search-index-group")
    public void onThreadEvent(ThreadEvent event) {
        log.debug("Indexing for {}", event);
        if (event.action().isUpsert()) {
            searchIndexer.indexThread(event.threadId());
        } else {
            searchIndexer.deleteThread(event.threadId());
        }
    }

    @KafkaListener(topics = "${app.kafka.topics.comment-events}", groupId = "search-index-group")
    public void onCommentEvent(CommentEvent event) {
        log.debug("Indexing for {}", event);
        if (event.action().isUpsert()) {
            searchIndexer.indexComment(event.commentId());
        } else {
            searchIndexer.deleteComment(event.commentId());
        }
    }
}
