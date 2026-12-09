package com.forum.user;

public enum UserRole {
    USER,
    MODERATOR,
    ADMIN;

    /** Roles are declared from lowest to highest, so ADMIN outranks MODERATOR, which outranks USER. */
    public boolean atLeast(UserRole other) {
        return compareTo(other) >= 0;
    }

    /** Staff (moderators and admins) may act on other people's content, within the hierarchy above. */
    public boolean isStaff() {
        return this != USER;
    }
}
