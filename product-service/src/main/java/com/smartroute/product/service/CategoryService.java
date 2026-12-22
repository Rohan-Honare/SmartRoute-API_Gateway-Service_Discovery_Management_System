package com.smartroute.product.service;

import com.smartroute.product.dto.CategoryRequest;
import com.smartroute.product.dto.CategoryResponse;
import com.smartroute.product.entity.Category;
import com.smartroute.product.exception.ConflictException;
import com.smartroute.product.exception.ResourceNotFoundException;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business rules for categories: unique names and no deletion while products still use the category. */
@Service
public class CategoryService {

    private static final Logger log = LoggerFactory.getLogger(CategoryService.class);

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : productRepository.countProductsPerCategory()) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .map(c -> CategoryResponse.from(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(Long id) {
        Category category = find(id);
        return CategoryResponse.from(category, productRepository.countByCategory(id));
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists: " + name);
        }
        Category saved = categoryRepository.save(new Category(name, clean(request.description())));
        log.info("Category created id={} name={}", saved.getId(), saved.getName());
        return CategoryResponse.from(saved, 0);
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = find(id);
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("Category name already exists: " + name);
        }
        category.setName(name);
        category.setDescription(clean(request.description()));
        Category saved = categoryRepository.saveAndFlush(category);
        log.info("Category updated id={}", id);
        return CategoryResponse.from(saved, productRepository.countByCategory(id));
    }

    @Transactional
    public void delete(Long id) {
        Category category = find(id);
        if (productRepository.existsByCategoryId(id)) {
            throw new ConflictException("Category still has products and cannot be deleted");
        }
        categoryRepository.delete(category);
        log.info("Category deleted id={}", id);
    }

    private Category find(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
