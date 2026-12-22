package com.smartroute.product.service;

import com.smartroute.product.dto.PageResponse;
import com.smartroute.product.dto.ProductRequest;
import com.smartroute.product.dto.ProductResponse;
import com.smartroute.product.entity.Category;
import com.smartroute.product.entity.Product;
import com.smartroute.product.exception.BadRequestException;
import com.smartroute.product.exception.ConflictException;
import com.smartroute.product.exception.ResourceNotFoundException;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import com.smartroute.product.repository.ProductSpecification;
import java.math.BigDecimal;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Product catalogue rules. The "admin" flag decides visibility: non-admin callers only ever see
 * active products, while an admin can see everything and may filter on "active".
 */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    /** Fields a client may sort by. */
    static final Set<String> SORT_FIELDS = Set.of("id", "name", "price", "stockQuantity", "createdAt");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(String search, Long categoryId, BigDecimal minPrice,
                                                BigDecimal maxPrice, Boolean active, int page, int size,
                                                String sort, boolean admin) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("minPrice must not be greater than maxPrice");
        }
        Pageable pageable = PageableFactory.create(page, size, sort, SORT_FIELDS,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Boolean effectiveActive = admin ? active : Boolean.TRUE;
        Page<Product> result = productRepository.findAll(
                ProductSpecification.filter(search, categoryId, minPrice, maxPrice, effectiveActive), pageable);
        return PageResponse.from(result.map(ProductResponse::from));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id, boolean admin) {
        Product product = find(id);
        if (!product.isActive() && !admin) {
            throw new ResourceNotFoundException("Product not found: " + id);
        }
        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = request.sku().trim();
        if (productRepository.existsBySku(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        Category category = findCategory(request.categoryId());
        Product product = new Product();
        apply(product, request, category, sku);
        product.setActive(request.active() == null || request.active());
        Product saved = productRepository.save(product);
        log.info("Product created id={} sku={}", saved.getId(), saved.getSku());
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = find(id);
        String sku = request.sku().trim();
        if (productRepository.existsBySkuAndIdNot(sku, id)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        Category category = findCategory(request.categoryId());
        apply(product, request, category, sku);
        if (request.active() != null) {
            product.setActive(request.active());
        }
        Product saved = productRepository.saveAndFlush(product);
        log.info("Product updated id={}", id);
        return ProductResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        Product product = find(id);
        productRepository.delete(product);
        log.info("Product deleted id={}", id);
    }

    private void apply(Product product, ProductRequest request, Category category, String sku) {
        product.setName(request.name().trim());
        product.setDescription(clean(request.description()));
        product.setSku(sku);
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        product.setImageUrl(clean(request.imageUrl()));
        product.setCategory(category);
    }

    private Product find(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
    }

    private Category findCategory(Long id) {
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
