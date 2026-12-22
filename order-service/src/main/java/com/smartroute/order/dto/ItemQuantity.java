package com.smartroute.order.dto;

/** One product and a quantity, used in the internal reserve/release calls to product-service. */
public record ItemQuantity(Long productId, int quantity) {
}
