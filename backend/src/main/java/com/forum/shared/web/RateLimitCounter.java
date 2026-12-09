package com.forum.shared.web;

/** Counts hits per key inside a fixed window. */
public interface RateLimitCounter {

    /**
     * Registers one hit.
     *
     * @param key      bucket (client + rule)
     * @param windowMs window length; the first hit of a window starts it
     */
    Hit hit(String key, long windowMs);

    /** Forgets every counter (tests share one client address). */
    void reset();

    /** @param count hits in the current window including this one; @param retryAfterMs time until the window ends */
    record Hit(long count, long retryAfterMs) {}
}
