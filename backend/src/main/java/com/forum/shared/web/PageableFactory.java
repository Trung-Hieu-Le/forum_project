package com.forum.shared.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class PageableFactory {

    private PageableFactory() {
        throw new AssertionError("Utility class");
    }

    public static Pageable of(int page, int size) {
        return PageRequest.of(page, cappedSize(size));
    }

    public static Pageable of(int page, int size, Sort sort) {
        return PageRequest.of(page, cappedSize(size), sort);
    }

    private static int cappedSize(int size) {
        return Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
    }
}
