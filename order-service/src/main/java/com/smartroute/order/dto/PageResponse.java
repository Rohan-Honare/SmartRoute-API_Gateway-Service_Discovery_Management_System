package com.smartroute.order.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** The common page body (contract section 5). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages,
                              boolean first, boolean last) {

    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        List<T> content = page.getContent().stream().map(mapper).toList();
        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages(), page.isFirst(), page.isLast());
    }
}
