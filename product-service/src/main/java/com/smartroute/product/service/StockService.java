package com.smartroute.product.service;

import com.smartroute.product.dto.ReserveResponse;
import com.smartroute.product.dto.ReservedItemResponse;
import com.smartroute.product.dto.StockItemRequest;
import com.smartroute.product.dto.StockRequest;
import com.smartroute.product.entity.Product;
import com.smartroute.product.exception.ConflictException;
import com.smartroute.product.exception.ResourceNotFoundException;
import com.smartroute.product.repository.ProductRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock reservation used by the order-service. reserve() is all-or-nothing: it runs in one
 * transaction and any failure throws a RuntimeException, which makes Spring roll back every
 * decrement done so far. Items are processed in ascending product id order so two concurrent
 * orders always lock rows in the same order, which avoids database deadlocks.
 */
@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final ProductRepository productRepository;

    public StockService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public ReserveResponse reserve(StockRequest request) {
        Map<Long, Integer> sorted = mergeAndSort(request);
        List<ReservedItemResponse> reserved = new ArrayList<>();

        for (Map.Entry<Long, Integer> entry : sorted.entrySet()) {
            Long productId = entry.getKey();
            int quantity = entry.getValue();
            int updated = productRepository.decrementStock(productId, quantity, Instant.now());
            if (updated == 0) {
                Product product = productRepository.findById(productId).orElse(null);
                if (product == null || !product.isActive()) {
                    log.warn("Reserve failed: product {} not found or inactive", productId);
                    throw new ResourceNotFoundException("Product not found: " + productId);
                }
                log.warn("Reserve failed: insufficient stock for product {} (requested {})", productId, quantity);
                throw new ConflictException("Insufficient stock for product " + productId);
            }
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
            reserved.add(new ReservedItemResponse(productId, product.getName(), product.getPrice(), quantity));
        }
        log.info("Reserved stock for {} product(s)", reserved.size());
        return new ReserveResponse(reserved);
    }

    @Transactional
    public void release(StockRequest request) {
        Map<Long, Integer> sorted = mergeAndSort(request);
        for (Map.Entry<Long, Integer> entry : sorted.entrySet()) {
            int updated = productRepository.incrementStock(entry.getKey(), entry.getValue(), Instant.now());
            if (updated == 0) {
                throw new ResourceNotFoundException("Product not found: " + entry.getKey());
            }
        }
        log.info("Released stock for {} product(s)", sorted.size());
    }

    /** Merges duplicate product ids (summing quantities) and orders them by id (TreeMap is sorted by key). */
    private Map<Long, Integer> mergeAndSort(StockRequest request) {
        Map<Long, Integer> sorted = new TreeMap<>();
        for (StockItemRequest item : request.items()) {
            sorted.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return sorted;
    }
}
