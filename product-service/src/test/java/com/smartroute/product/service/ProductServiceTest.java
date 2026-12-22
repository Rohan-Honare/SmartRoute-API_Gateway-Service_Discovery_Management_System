package com.smartroute.product.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

/** Unit tests of ProductService with the repositories mocked (no Spring context, no database). */
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private ProductService productService;

    private Category category() {
        return new Category("Books", "Books");
    }

    private Product product(boolean active) {
        Product p = new Product();
        p.setName("Effective Java");
        p.setSku("BOOK-1");
        p.setPrice(new BigDecimal("749.00"));
        p.setStockQuantity(5);
        p.setActive(active);
        p.setCategory(category());
        return p;
    }

    private ProductRequest request(String sku) {
        return new ProductRequest("Effective Java", "Great book", sku, new BigDecimal("749.00"), 5, 1L, null, null);
    }

    @Test
    void createSavesProductAndDefaultsToActive() {
        when(productRepository.existsBySku("BOOK-1")).thenReturn(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category()));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = productService.create(request(" BOOK-1 "));

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().getSku()).isEqualTo("BOOK-1");
        assertThat(captor.getValue().isActive()).isTrue();
        assertThat(response.categoryName()).isEqualTo("Books");
        assertThat(response.price()).isEqualByComparingTo("749.00");
    }

    @Test
    void createWithDuplicateSkuThrowsConflict() {
        when(productRepository.existsBySku("BOOK-1")).thenReturn(true);

        assertThatThrownBy(() -> productService.create(request("BOOK-1")))
                .isInstanceOf(ConflictException.class);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void createWithUnknownCategoryThrowsNotFound() {
        when(productRepository.existsBySku("BOOK-1")).thenReturn(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.create(request("BOOK-1")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getInactiveProductIsHiddenFromNonAdmin() {
        when(productRepository.findById(7L)).thenReturn(Optional.of(product(false)));

        assertThatThrownBy(() -> productService.get(7L, false))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(productService.get(7L, true).active()).isFalse();
    }

    @Test
    void deleteUnknownProductThrowsNotFound() {
        when(productRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.delete(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void searchRejectsUnknownSortField() {
        assertThatThrownBy(() -> productService.search(null, null, null, null, null, 0, 20, "password,asc", false))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchRejectsInvertedPriceRange() {
        assertThatThrownBy(() -> productService.search(null, null, new BigDecimal("10"), new BigDecimal("5"),
                null, 0, 20, null, false)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchCapsSizeAtOneHundred() {
        when(productRepository.findAll(ArgumentMatchers.<Specification<Product>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product(true)), PageRequest.of(0, 100), 1));

        PageResponse<ProductResponse> response =
                productService.search("java", null, null, null, null, 0, 500, "price,desc", false);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(productRepository).findAll(ArgumentMatchers.<Specification<Product>>any(), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
        assertThat(captor.getValue().getSort().getOrderFor("price")).isNotNull();
        assertThat(response.content()).hasSize(1);
        assertThat(response.totalElements()).isEqualTo(1);
    }

    @Test
    void searchReturnsEmptyPage() {
        Page<Product> empty = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(productRepository.findAll(ArgumentMatchers.<Specification<Product>>any(), any(Pageable.class)))
                .thenReturn(empty);

        PageResponse<ProductResponse> response =
                productService.search(null, null, null, null, null, 0, 20, null, true);

        assertThat(response.content()).isEmpty();
        assertThat(response.first()).isTrue();
        assertThat(response.last()).isTrue();
    }
}
