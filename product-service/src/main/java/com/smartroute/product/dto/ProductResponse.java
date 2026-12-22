package com.smartroute.product.dto;

import com.smartroute.product.entity.Product;
import java.math.BigDecimal;
import java.time.Instant;

/** Product as returned by the API. Must be built while the product's category is still loadable (inside a transaction). */
public record ProductResponse(
        Long id,
        String name,
        String description,
        String sku,
        BigDecimal price,
        int stockQuantity,
        boolean active,
        String imageUrl,
        Long categoryId,
        String categoryName,
        Instant createdAt,
        Instant updatedAt) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getSku(), p.getPrice(),
                p.getStockQuantity(), p.isActive(), p.getImageUrl(),
                p.getCategory().getId(), p.getCategory().getName(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
