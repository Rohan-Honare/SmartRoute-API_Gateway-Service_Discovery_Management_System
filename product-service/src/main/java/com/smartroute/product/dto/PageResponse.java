package com.smartroute.product.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** The common page body of every SmartRoute list endpoint (service-contract.md section 5). */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static <T> PageResponse<T> from(Page<T> p) {
        return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(),
                p.getTotalPages(), p.isFirst(), p.isLast());
    }
}
