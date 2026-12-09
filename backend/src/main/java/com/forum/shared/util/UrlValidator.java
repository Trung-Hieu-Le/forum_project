package com.forum.shared.util;


import com.forum.shared.error.ValidationException;

public final class UrlValidator {

    private UrlValidator() {
        throw new AssertionError("Utility class");
    }

    public static void validateAvatarUrl(String avatar, int maxLength) {
        if (avatar == null || avatar.isBlank()) {
            return;
        }
        if (avatar.length() > maxLength) {
            throw new ValidationException("profile.avatar.tooLong");
        }
        String trimmed = avatar.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw new ValidationException("profile.avatar.invalid");
        }
    }
}
