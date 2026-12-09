package com.forum.shared.web;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable JSON shape for a page of results, independent of Spring Data's {@code Page} implementations. */
public record PageResponse<T>(
    List<T> content,
    int number,
    int size,
    long totalElements,
    int totalPages,
    boolean first,
    boolean last
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
            page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }
}
