package com.forum.thread;

import java.util.List;

public record ThreadFeedCacheValue(
    List<ThreadResponse> content,
    long totalElements
) {}
