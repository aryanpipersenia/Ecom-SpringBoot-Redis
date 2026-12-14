package com.kodekerdos.ecommerce.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * A plain wrapper around a page of results.
 *
 * <p>Why not return Spring's {@code Page} directly? Because its JSON shape is an
 * implementation detail that has changed between Spring versions. This record
 * gives us a stable, explicit API response — and, importantly for this project,
 * something clean to serialize into Redis.</p>
 *
 * @param <T> type of the elements in {@code content}
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {

    /** Maps a Spring Data {@code Page<T>} into our {@code PageResponse<T>}. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }
}
