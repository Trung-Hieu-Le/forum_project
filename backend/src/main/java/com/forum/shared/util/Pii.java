package com.forum.shared.util;

/** Helpers for keeping personal data out of logs. */
public final class Pii {

    private Pii() {
    }

    /** {@code alice@example.com} becomes {@code a***@example.com}; anything that is not an address becomes {@code ***}. */
    public static String maskEmail(String email) {
        if (email == null) {
            return "null";
        }
        int at = email.indexOf('@');
        if (at < 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
