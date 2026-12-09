package com.forum.shared.util;

public final class ContentConstants {

    private ContentConstants() {
        throw new AssertionError("Utility class");
    }

    public static final int MAX_THREAD_BODY_LENGTH = 50_000;
    public static final int MAX_COMMENT_BODY_LENGTH = 5_000;
}
