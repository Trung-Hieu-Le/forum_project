package com.forum.search;

import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.forum.thread.ThreadSearchIndex;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Service;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Read side of search: queries the index. Writes live in {@link SearchIndexer}. */
@Service
@RequiredArgsConstructor
@Slf4j
public class SearchService implements ThreadSearchIndex {
    private static final String TYPE_THREAD = SearchIndexer.TYPE_THREAD;
    private static final String TYPE_COMMENT = SearchIndexer.TYPE_COMMENT;

    private final ElasticsearchOperations elasticsearchOperations;

    public Page<SearchResultResponse> search(String query, String type, Long viewerId, boolean viewerIsStaff, Pageable pageable) {
        if (query == null || query.trim().isEmpty()) {
            return Page.empty(pageable);
        }

        Query finalQuery = buildQuery(query, type, viewerId, viewerIsStaff);

        NativeQuery searchQuery = NativeQuery.builder()
            .withQuery(finalQuery)
            .withPageable(pageable)
            .build();

        SearchHits<SearchDocument> searchHits = elasticsearchOperations.search(searchQuery, SearchDocument.class);

        List<SearchResultResponse> results = searchHits.stream()
            .map(SearchHit::getContent)
            .map(this::toSearchResult)
            .collect(Collectors.toList());

        return new PageImpl<>(results, pageable, searchHits.getTotalHits());
    }

    /**
     * Ids of the threads (not comments) matching {@code keyword}, best match first, already filtered for the
     * viewer. Empty Optional when Elasticsearch cannot answer, so the caller can fall back to the database.
     */
    @Override
    public Optional<Page<Long>> searchThreadIds(String keyword, Long viewerId, boolean viewerIsStaff, Pageable pageable) {
        try {
            Query query = buildQuery(keyword, TYPE_THREAD, viewerId, viewerIsStaff);
            NativeQuery searchQuery = NativeQuery.builder()
                .withQuery(query)
                .withPageable(PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()))
                .build();
            SearchHits<SearchDocument> hits = elasticsearchOperations.search(searchQuery, SearchDocument.class);
            List<Long> ids = hits.stream().map(hit -> hit.getContent().getThreadId()).toList();
            return Optional.of(new PageImpl<>(ids, pageable, hits.getTotalHits()));
        } catch (RuntimeException e) {
            log.warn("Elasticsearch thread search failed, falling back to the database: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private Query buildQuery(String query, String type, Long viewerId, boolean viewerIsStaff) {
        List<Query> mustQueries = new ArrayList<>();
        List<Query> shouldQueries = new ArrayList<>();
        List<Query> filterQueries = new ArrayList<>();

        // Multi-match query on title and body
        Query multiMatch = Query.of(q -> q
            .multiMatch(m -> m
                .query(query.trim())
                .fields("title^2", "body")
            )
        );
        mustQueries.add(multiMatch);

        // Type filter if specified
        if (type != null && !type.isBlank()) {
            String normalized = type.trim().toUpperCase(java.util.Locale.ROOT);
            if (!TYPE_THREAD.equals(normalized) && !TYPE_COMMENT.equals(normalized)) {
                throw new com.forum.shared.error.ValidationException("search.type.invalid");
            }
            filterQueries.add(Query.of(q -> q.term(t -> t.field("type").value(normalized))));
        }

        // Visibility filter: PUBLIC OR owner OR admin
        if (!viewerIsStaff) {
            Query publicVisibility = Query.of(q -> q.term(t -> t.field("visibility").value(Visibility.PUBLIC.name())));
            Query isOwner = Query.of(q -> q.term(t -> t.field("ownerId").value(viewerId)));
            shouldQueries.add(publicVisibility);
            shouldQueries.add(isOwner);
        }

        filterQueries.add(Query.of(q -> q.terms(t -> t.field("status").terms(v -> v.value(
            ThreadStatus.LISTED.stream().map(status -> FieldValue.of(status.name())).toList())))));

        if (!viewerIsStaff) {
            filterQueries.add(Query.of(q -> q.bool(b -> b
                .should(s -> s.term(t -> t.field("type").value(TYPE_THREAD)))
                .should(s -> s.bool(bb -> bb
                    .must(m -> m.term(t -> t.field("type").value(TYPE_COMMENT)))
                    .must(m -> m.term(t -> t.field("visible").value(true)))
                    .must(m -> m.term(t -> t.field("deleted").value(false)))
                ))
            )));
        }

        BoolQuery.Builder boolBuilder = new BoolQuery.Builder();
        mustQueries.forEach(boolBuilder::must);
        filterQueries.forEach(boolBuilder::filter);
        
        if (!shouldQueries.isEmpty() && !viewerIsStaff) {
            boolBuilder.should(shouldQueries);
            boolBuilder.minimumShouldMatch("1");
        }

        return Query.of(q -> q.bool(boolBuilder.build()));
    }

    private SearchResultResponse toSearchResult(SearchDocument doc) {
        return new SearchResultResponse(
            doc.getType(),
            doc.getThreadId(),
            doc.getCommentId(),
            doc.getTitle(),
            truncate(doc.getBody(), 200),
            doc.getAuthorUsername(),
            doc.getTopicName(),
            doc.getCreatedAt() == null ? null : doc.getCreatedAt().toInstant(ZoneOffset.UTC));
    }


    private String truncate(String text, int length) {
        if (text == null || text.length() <= length) {
            return text;
        }
        return text.substring(0, length) + "...";
    }
}
