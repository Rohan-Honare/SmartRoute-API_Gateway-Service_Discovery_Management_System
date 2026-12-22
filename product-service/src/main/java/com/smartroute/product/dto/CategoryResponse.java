package com.smartroute.product.dto;

import com.smartroute.product.entity.Category;
import java.time.Instant;

/** Category as returned by the API, including how many products it contains. */
public record CategoryResponse(
        Long id,
        String name,
        String description,
        long productCount,
        Instant createdAt,
        Instant updatedAt) {

    public static CategoryResponse from(Category c, long productCount) {
        return new CategoryResponse(c.getId(), c.getName(), c.getDescription(), productCount,
                c.getCreatedAt(), c.getUpdatedAt());
    }
}
