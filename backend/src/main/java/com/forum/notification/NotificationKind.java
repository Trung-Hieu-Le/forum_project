package com.forum.notification;

public enum NotificationKind {
    THREAD_COMMENT,
    COMMENT_REPLY,
    /** A disabled user asks the admin who disabled them to lift it. Has no thread. */
    ENABLE_REQUEST,
    /** A comment on a thread the recipient follows. */
    FOLLOWED_THREAD_COMMENT,
    /** A new thread by a user the recipient follows. */
    FOLLOWED_USER_POST
}
