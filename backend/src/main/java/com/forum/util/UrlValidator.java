package com.forum.util;

import com.forum.exception.ValidationException;

public final class UrlValidator {

    private UrlValidator() {
        throw new AssertionError("Utility class");
    }

    public static void validateAvatarUrl(String avatar) {
        if (avatar == null || avatar.isBlank()) {
            return;
        }
        if (avatar.length() > 2048) {
            throw new ValidationException("profile.avatar.tooLong");
        }
        String trimmed = avatar.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw new ValidationException("profile.avatar.invalid");
        }
    }
}
