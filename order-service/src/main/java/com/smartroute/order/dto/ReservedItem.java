package com.smartroute.order.dto;

import java.math.BigDecimal;

/** One reserved line returned by product-service, including the current name and price. */
public record ReservedItem(Long productId, String productName, BigDecimal unitPrice, int quantity) {
}
