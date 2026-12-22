package com.smartroute.product.service;

import com.smartroute.product.exception.BadRequestException;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Builds a Pageable from the page/size/sort query parameters. Sorting only by whitelisted fields
 * prevents clients from sorting on arbitrary columns; size is capped at 100.
 */
public final class PageableFactory {

    public static final int MAX_SIZE = 100;

    private PageableFactory() {
    }

    public static Pageable create(int page, int size, String sort, Set<String> allowedFields, Sort defaultSort) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be at least 1");
        }
        int cappedSize = Math.min(size, MAX_SIZE);

        Sort resolved = defaultSort;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            if (parts.length > 2) {
                throw new BadRequestException("sort must look like <field>,<asc|desc>");
            }
            String field = parts[0].trim();
            if (!allowedFields.contains(field)) {
                throw new BadRequestException("Unknown sort field '" + field + "'. Allowed: "
                        + String.join(", ", allowedFields));
            }
            Sort.Direction direction = Sort.Direction.ASC;
            if (parts.length == 2) {
                String dir = parts[1].trim();
                if (dir.equalsIgnoreCase("desc")) {
                    direction = Sort.Direction.DESC;
                } else if (!dir.equalsIgnoreCase("asc")) {
                    throw new BadRequestException("Sort direction must be asc or desc");
                }
            }
            resolved = Sort.by(direction, field);
        }
        // id as a tie-breaker keeps page boundaries stable when many rows share the same value
        if (resolved.getOrderFor("id") == null) {
            resolved = resolved.and(Sort.by(Sort.Direction.ASC, "id"));
        }
        return PageRequest.of(page, cappedSize, resolved);
    }
}
