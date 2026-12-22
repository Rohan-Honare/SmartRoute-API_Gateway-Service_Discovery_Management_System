package com.smartroute.product.repository;

import com.smartroute.product.entity.Product;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Product persistence. JpaSpecificationExecutor allows dynamic filters (see ProductSpecification).
 * The stock queries are single atomic UPDATE statements, so two concurrent orders can never
 * both take the last item (the WHERE clause is evaluated by the database under a row lock).
 */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    boolean existsByCategoryId(Long categoryId);

    /** Loads the category in the same query to avoid one extra query per product row. */
    @Override
    @EntityGraph(attributePaths = {"category"})
    Page<Product> findAll(Specification<Product> spec, Pageable pageable);

    /** Rows of [categoryId, productCount]. */
    @Query("select p.category.id, count(p) from Product p group by p.category.id")
    List<Object[]> countProductsPerCategory();

    @Query("select count(p) from Product p where p.category.id = :categoryId")
    long countByCategory(@Param("categoryId") Long categoryId);

    /** Returns the number of rows changed: 0 means unknown, inactive or not enough stock. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.stockQuantity = p.stockQuantity - :qty, p.updatedAt = :now "
            + "where p.id = :id and p.active = true and p.stockQuantity >= :qty")
    int decrementStock(@Param("id") Long id, @Param("qty") int qty, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.stockQuantity = p.stockQuantity + :qty, p.updatedAt = :now where p.id = :id")
    int incrementStock(@Param("id") Long id, @Param("qty") int qty, @Param("now") Instant now);
}
