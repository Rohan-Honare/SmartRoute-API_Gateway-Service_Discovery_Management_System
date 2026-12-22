package com.smartroute.product.repository;

import com.smartroute.product.entity.Product;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Builds the dynamic WHERE clause of the product search. Each filter is optional: a null
 * (or blank) value simply adds no condition. A Specification is a small function that receives
 * the JPA Criteria API objects (root, query, builder) and returns a Predicate.
 */
public final class ProductSpecification {

    private ProductSpecification() {
    }

    public static Specification<Product> filter(String search, Long categoryId, BigDecimal minPrice,
                                                BigDecimal maxPrice, Boolean active) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase()) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("name")), pattern, '!'),
                        cb.like(cb.lower(root.<String>get("sku")), pattern, '!'),
                        cb.like(cb.lower(root.<String>get("description")), pattern, '!')));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("price"), maxPrice));
            }
            if (active != null) {
                predicates.add(cb.equal(root.<Boolean>get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Escapes LIKE wildcards (with '!' because a backslash is awkward in MySQL string literals) so user input such as "50%" is treated literally. */
    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
