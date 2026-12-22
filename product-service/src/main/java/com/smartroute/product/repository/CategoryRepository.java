package com.smartroute.product.repository;

import com.smartroute.product.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data generates the implementation of these methods from their names. */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
