package com.smartroute.product.dto;

import java.math.BigDecimal;

/** One reserved line: the order-service stores productName and unitPrice as a price snapshot. */
public record ReservedItemResponse(
        Long productId,
        String productName,
        BigDecimal unitPrice,
        int quantity) {
}
