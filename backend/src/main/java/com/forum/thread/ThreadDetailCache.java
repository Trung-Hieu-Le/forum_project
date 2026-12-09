package com.forum.thread;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Evicts one thread's cached detail. Done after commit: evicting earlier lets a concurrent reader
 * re-cache the old row before the change is visible.
 */
@Component
public class ThreadDetailCache {

    static final String NAME = "threadDetail";

    private final CacheManager cacheManager;

    public ThreadDetailCache(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void evictAfterCommit(Long threadId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(threadId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(threadId);
            }
        });
    }

    private void evict(Long threadId) {
        Cache cache = cacheManager.getCache(NAME);
        if (cache != null) {
            cache.evict(threadId);
        }
    }
}
