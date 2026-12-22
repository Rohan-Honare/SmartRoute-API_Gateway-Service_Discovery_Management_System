package com.smartroute.order.service;

import com.smartroute.order.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.TreeSet;

/**
 * Builds a Pageable from request parameters: size is capped at 100 and the sort field must be in a
 * whitelist (otherwise a client could sort by any column or trigger a server error).
 */
public final class PageableFactory {

    public static final int MAX_SIZE = 100;

    private PageableFactory() {
    }

    public static Pageable of(int page, int size, String sort, Set<String> allowedFields, Sort defaultSort) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be 1 or greater");
        }
        int cappedSize = Math.min(size, MAX_SIZE);
        Sort resolved = defaultSort;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            String field = parts[0].trim();
            if (!allowedFields.contains(field)) {
                throw new BadRequestException("Unknown sort field '" + field + "'. Allowed: "
                        + String.join(", ", new TreeSet<>(allowedFields)));
            }
            Sort.Direction direction = Sort.Direction.ASC;
            if (parts.length > 1) {
                String text = parts[1].trim();
                if (text.equalsIgnoreCase("desc")) {
                    direction = Sort.Direction.DESC;
                } else if (!text.equalsIgnoreCase("asc")) {
                    throw new BadRequestException("Sort direction must be asc or desc");
                }
            }
            resolved = Sort.by(direction, field);
            if (!field.equals("id")) {
                resolved = resolved.and(Sort.by(direction, "id"));
            }
        }
        return PageRequest.of(page, cappedSize, resolved);
    }
}
