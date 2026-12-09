package com.forum.thread;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

/** Full-text index of threads, implemented by the search feature so {@code thread} does not depend on it. */
public interface ThreadSearchIndex {

    /**
     * Ids of the threads matching {@code keyword}, best match first, filtered for the viewer. Empty when the
     * index cannot answer; the caller then falls back to the database.
     */
    Optional<Page<Long>> searchThreadIds(String keyword, Long viewerId, boolean viewerIsStaff, Pageable pageable);
}
