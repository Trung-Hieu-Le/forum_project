package com.forum.thread;

import com.forum.shared.error.ValidationException;
import org.springframework.data.domain.Sort;

import java.util.Set;

public final class ThreadSortFields {

    private static final Set<String> ALLOWED = Set.of(
        "createdAt", "updatedAt", "title", "viewCount", "commentCount"
    );

    private ThreadSortFields() {
        throw new AssertionError("Utility class");
    }

    public static String resolve(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "createdAt";
        }
        if (!ALLOWED.contains(sortBy)) {
            throw new ValidationException("thread.sort.invalid");
        }
        return sortBy;
    }

    public static Sort.Direction resolveDirection(String sortDir) {
        if (sortDir == null || sortDir.isBlank()) {
            return Sort.Direction.DESC;
        }
        return switch (sortDir.toUpperCase()) {
            case "ASC" -> Sort.Direction.ASC;
            case "DESC" -> Sort.Direction.DESC;
            default -> throw new ValidationException("thread.sort.invalid");
        };
    }
}
