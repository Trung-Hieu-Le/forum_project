package com.forum.thread;

import java.util.Set;

public enum ThreadStatus {
    ACTIVE,
    LOCKED,
    ARCHIVED,
    DELETED;

    /** Statuses shown in feeds, topic pages and search. A locked thread stays readable, only closed to writes. */
    public static final Set<ThreadStatus> LISTED = Set.of(ACTIVE, LOCKED);

    public boolean isListed() {
        return LISTED.contains(this);
    }
}
