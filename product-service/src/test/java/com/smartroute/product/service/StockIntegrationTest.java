package com.smartroute.product.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartroute.product.dto.ReserveResponse;
import com.smartroute.product.dto.StockItemRequest;
import com.smartroute.product.dto.StockRequest;
import com.smartroute.product.entity.Category;
import com.smartroute.product.entity.Product;
import com.smartroute.product.exception.ConflictException;
import com.smartroute.product.exception.ResourceNotFoundException;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs StockService against a real (H2) database. The test itself is NOT @Transactional, so the
 * service's own transaction commits or rolls back exactly like in production.
 */
@SpringBootTest
@ActiveProfiles("test")
class StockIntegrationTest {

    @Autowired
    private StockService stockService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    private Product first;
    private Product second;
    private Product inactive;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        Category category = categoryRepository.save(new Category("Stock test", null));
        first = productRepository.save(newProduct("STK-001", "First", "100.00", 5, true, category));
        second = productRepository.save(newProduct("STK-002", "Second", "250.50", 1, true, category));
        inactive = productRepository.save(newProduct("STK-003", "Hidden", "10.00", 9, false, category));
    }

    private Product newProduct(String sku, String name, String price, int stock, boolean active, Category c) {
        Product p = new Product();
        p.setSku(sku);
        p.setName(name);
        p.setPrice(new BigDecimal(price));
        p.setStockQuantity(stock);
        p.setActive(active);
        p.setCategory(c);
        return p;
    }

    private StockRequest request(StockItemRequest... items) {
        return new StockRequest(List.of(items));
    }

    private int stockOf(Product product) {
        return productRepository.findById(product.getId()).orElseThrow().getStockQuantity();
    }

    @Test
    void reserveDecrementsStockAndReturnsPriceSnapshot() {
        ReserveResponse response = stockService.reserve(request(
                new StockItemRequest(second.getId(), 1), new StockItemRequest(first.getId(), 2)));

        assertThat(response.items()).hasSize(2);
        // items come back sorted by product id
        assertThat(response.items().get(0).productId()).isEqualTo(first.getId());
        assertThat(response.items().get(0).productName()).isEqualTo("First");
        assertThat(response.items().get(0).unitPrice()).isEqualByComparingTo("100.00");
        assertThat(response.items().get(0).quantity()).isEqualTo(2);
        assertThat(stockOf(first)).isEqualTo(3);
        assertThat(stockOf(second)).isEqualTo(0);
    }

    @Test
    void insufficientStockRollsBackEveryItem() {
        assertThatThrownBy(() -> stockService.reserve(request(
                new StockItemRequest(first.getId(), 2), new StockItemRequest(second.getId(), 3))))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Insufficient stock for product " + second.getId());

        assertThat(stockOf(first)).isEqualTo(5);
        assertThat(stockOf(second)).isEqualTo(1);
    }

    @Test
    void inactiveProductIsReportedAsNotFoundAndNothingChanges() {
        assertThatThrownBy(() -> stockService.reserve(request(
                new StockItemRequest(first.getId(), 1), new StockItemRequest(inactive.getId(), 1))))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(stockOf(first)).isEqualTo(5);
        assertThat(stockOf(inactive)).isEqualTo(9);
    }

    @Test
    void unknownProductIsReportedAsNotFound() {
        assertThatThrownBy(() -> stockService.reserve(request(new StockItemRequest(987654L, 1))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void duplicateItemsAreMerged() {
        stockService.reserve(request(new StockItemRequest(first.getId(), 2), new StockItemRequest(first.getId(), 2)));

        assertThat(stockOf(first)).isEqualTo(1);
    }

    @Test
    void releaseRestoresStock() {
        stockService.reserve(request(new StockItemRequest(first.getId(), 4)));
        assertThat(stockOf(first)).isEqualTo(1);

        stockService.release(request(new StockItemRequest(first.getId(), 4)));

        assertThat(stockOf(first)).isEqualTo(5);
    }

    @Test
    void releaseOfUnknownProductIsNotFound() {
        assertThatThrownBy(() -> stockService.release(request(new StockItemRequest(987654L, 1))))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
