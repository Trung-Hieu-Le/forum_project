package com.forum.search;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/** Runs the full Elasticsearch reindex in the background, at most one at a time per instance. */
@Component
@RequiredArgsConstructor
@Slf4j
class SearchReindexer {

    private final SearchIndexer searchIndexer;
    private final AtomicBoolean running = new AtomicBoolean();

    /** @return false if a reindex is already running */
    public boolean start() {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        Thread.ofVirtual().name("search-reindex").start(() -> {
            try {
                searchIndexer.reindexAll();
            } catch (Exception e) {
                log.error("Reindex failed", e);
            } finally {
                running.set(false);
            }
        });
        return true;
    }
}
