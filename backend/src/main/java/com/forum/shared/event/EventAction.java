package com.forum.shared.event;

public enum EventAction {
    CREATED, UPDATED, DELETED, HIDDEN, UNHIDDEN;

    /** Whether the indexed copy of the thing should be refreshed (as opposed to removed). */
    public boolean isUpsert() {
        return this != DELETED;
    }
}
