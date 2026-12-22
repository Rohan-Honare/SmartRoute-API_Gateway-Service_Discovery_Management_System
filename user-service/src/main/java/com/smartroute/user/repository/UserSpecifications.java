package com.smartroute.user.repository;

import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the dynamic WHERE clause for the admin user search. A Specification is a reusable
 * piece of a JPA Criteria query; only the filters that were supplied are added.
 */
public final class UserSpecifications {

    /** Escape character used in LIKE patterns ('!' is safe on both MySQL and H2). */
    private static final char ESCAPE = '!';

    private UserSpecifications() {
    }

    public static Specification<User> filter(String search, String roleName, Boolean enabled) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("fullName")), pattern, ESCAPE),
                        cb.like(cb.lower(root.<String>get("email")), pattern, ESCAPE)));
            }

            if (roleName != null && !roleName.isBlank()) {
                Join<User, Role> roles = root.join("roles");
                predicates.add(cb.equal(roles.<String>get("name"), roleName.trim().toUpperCase(Locale.ROOT)));
                if (query != null) {
                    query.distinct(true);
                }
            }

            if (enabled != null) {
                predicates.add(cb.equal(root.<Boolean>get("enabled"), enabled));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
