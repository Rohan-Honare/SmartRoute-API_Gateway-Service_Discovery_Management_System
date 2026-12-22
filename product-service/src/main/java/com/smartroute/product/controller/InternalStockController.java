package com.smartroute.product.controller;

import com.smartroute.product.dto.ReserveResponse;
import com.smartroute.product.dto.StockRequest;
import com.smartroute.product.service.StockService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoints used by the order-service. They are not routed by the gateway and
 * are protected by the X-Internal-Key header (see InternalApiKeyFilter).
 */
@RestController
@RequestMapping("/internal/products")
public class InternalStockController {

    private final StockService stockService;

    public InternalStockController(StockService stockService) {
        this.stockService = stockService;
    }

    @PostMapping("/reserve")
    public ReserveResponse reserve(@Valid @RequestBody StockRequest request) {
        return stockService.reserve(request);
    }

    @PostMapping("/release")
    public ResponseEntity<Void> release(@Valid @RequestBody StockRequest request) {
        stockService.release(request);
        return ResponseEntity.noContent().build();
    }
}
