package com.forum.search;

import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.forum.comment.Comment;
import com.forum.comment.CommentRepository;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Write side of the search index: keeps documents in step with threads and comments. Queries live in {@link SearchService}. */
@Service
@RequiredArgsConstructor
@Slf4j
class SearchIndexer {
    static final String TYPE_THREAD = "THREAD";
    static final String TYPE_COMMENT = "COMMENT";

    private static final int REINDEX_PAGE_SIZE = 200;

    private final SearchDocumentRepository searchDocumentRepository;
    private final ThreadRepository threadRepository;
    private final CommentRepository commentRepository;
    private final ElasticsearchOperations elasticsearchOperations;

    @Transactional
    public void indexThread(Long threadId) {
        Optional<ForumThread> threadOpt = threadRepository.findByIdWithDetails(threadId);
        if (threadOpt.isEmpty()) {
            log.warn("Thread {} not found for indexing", threadId);
            return;
        }

        ForumThread thread = threadOpt.get();
        if (thread.getStatus() == ThreadStatus.DELETED) {
            deleteThread(threadId);
            return;
        }

        searchDocumentRepository.save(toThreadDocument(thread));

        // Comment documents copy the thread's visibility/status for search filtering,
        // so they must be refreshed whenever the thread changes (hide, lock, archive...).
        List<SearchDocument> commentDocs = commentDocumentsOf(thread);
        if (!commentDocs.isEmpty()) {
            searchDocumentRepository.saveAll(commentDocs);
        }
        log.info("Indexed thread: {} ({} comments refreshed)", threadId, commentDocs.size());
    }

    @Transactional
    public void indexComment(Long commentId) {
        Optional<Comment> commentOpt = commentRepository.findByIdWithSearchGraph(commentId);
        if (commentOpt.isEmpty()) {
            log.warn("Comment {} not found for indexing", commentId);
            return;
        }

        Comment comment = commentOpt.get();
        ForumThread thread = comment.getThread();
        if (thread.getStatus() == ThreadStatus.DELETED) {
            deleteComment(commentId);
            return;
        }

        searchDocumentRepository.save(toCommentDocument(comment, thread));
        log.info("Indexed comment: {}", commentId);
    }

    private SearchDocument toThreadDocument(ForumThread thread) {
        SearchDocument doc = new SearchDocument();
        doc.setId("thread-" + thread.getId());
        doc.setType(TYPE_THREAD);
        doc.setThreadId(thread.getId());
        doc.setCommentId(null);
        doc.setTitle(thread.getTitle());
        doc.setBody(stripHtml(thread.getBody()));
        doc.setAuthorUsername(thread.getCreatedBy().getUsername());
        doc.setAuthorId(thread.getCreatedBy().getId());
        doc.setTopicName(thread.getTopic().getName());
        doc.setVisibility(thread.getVisibility().name());
        doc.setOwnerId(thread.getCreatedBy().getId());
        doc.setStatus(thread.getStatus().name());
        doc.setVisible(null);
        doc.setDeleted(null);
        doc.setCreatedAt(toUtc(thread.getCreatedAt()));

        return doc;
    }

    private List<SearchDocument> commentDocumentsOf(ForumThread thread) {
        return commentRepository.findActiveByThreadIdForSearch(thread.getId()).stream()
            .map(comment -> toCommentDocument(comment, thread))
            .collect(Collectors.toList());
    }

    private SearchDocument toCommentDocument(Comment comment, ForumThread thread) {
        SearchDocument doc = new SearchDocument();
        doc.setId("comment-" + comment.getId());
        doc.setType(TYPE_COMMENT);
        doc.setThreadId(thread.getId());
        doc.setCommentId(comment.getId());
        doc.setTitle(null);
        doc.setBody(stripHtml(comment.getBody()));
        doc.setAuthorUsername(comment.getCreatedBy().getUsername());
        doc.setAuthorId(comment.getCreatedBy().getId());
        doc.setTopicName(thread.getTopic().getName());
        doc.setVisibility(thread.getVisibility().name());
        doc.setOwnerId(thread.getCreatedBy().getId());
        doc.setStatus(thread.getStatus().name());
        doc.setVisible(comment.getVisible());
        doc.setDeleted(comment.getDeleted());
        doc.setCreatedAt(toUtc(comment.getCreatedAt()));
        return doc;
    }

    public void deleteThread(Long threadId) {
        String docId = "thread-" + threadId;
        searchDocumentRepository.deleteById(docId);
        // Delete all comments of this thread
        searchDocumentRepository.deleteByThreadId(threadId);
        log.info("Deleted thread from index: {}", threadId);
    }

    public void deleteComment(Long commentId) {
        String docId = "comment-" + commentId;
        searchDocumentRepository.deleteById(docId);
        log.info("Deleted comment from index: {}", commentId);
    }

    /**
     * Rebuilds the whole index: every non-deleted thread with its comments, in pages and bulk writes, then removes
     * documents that no longer have a source row. Pruning is skipped if any page failed so the index never shrinks
     * on a partial run.
     */
    @Transactional(readOnly = true)
    public void reindexAll() {
        log.info("Starting full reindex...");
        Set<String> indexedIds = new HashSet<>();
        boolean complete = true;

        Pageable page = PageRequest.of(0, REINDEX_PAGE_SIZE, Sort.by("id"));
        Page<ForumThread> threads;
        do {
            threads = threadRepository.findByStatusNot(ThreadStatus.DELETED, page);
            try {
                List<SearchDocument> docs = new ArrayList<>();
                for (ForumThread thread : threads) {
                    docs.add(toThreadDocument(thread));
                    docs.addAll(commentDocumentsOf(thread));
                }
                searchDocumentRepository.saveAll(docs);
                docs.forEach(doc -> indexedIds.add(doc.getId()));
            } catch (Exception e) {
                complete = false;
                log.error("Failed to index threads page {}: {}", page.getPageNumber(), e.getMessage(), e);
            }
            page = threads.nextPageable();
        } while (threads.hasNext());

        if (complete) {
            pruneStaleDocuments(indexedIds);
        } else {
            log.warn("Reindex incomplete; skipping prune so existing documents stay searchable");
        }
        log.info("Reindex completed: {} documents", indexedIds.size());
    }

    private void pruneStaleDocuments(Set<String> indexedIds) {
        NativeQuery all = NativeQuery.builder()
            .withQuery(Query.of(q -> q.matchAll(m -> m)))
            .withPageable(PageRequest.of(0, 10_000))
            .build();
        SearchHits<SearchDocument> existing = elasticsearchOperations.search(all, SearchDocument.class);
        for (SearchHit<SearchDocument> hit : existing) {
            String id = hit.getContent().getId();
            if (id != null && !indexedIds.contains(id)) {
                searchDocumentRepository.deleteById(id);
            }
        }
    }

    private static LocalDateTime toUtc(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private String stripHtml(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parse(html).text();
    }
}
