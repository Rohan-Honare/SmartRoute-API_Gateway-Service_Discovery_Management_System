package com.smartroute.order.dto;

import java.util.List;

/** Body sent to product-service for both /internal/products/reserve and /release. */
public record ReserveRequest(List<ItemQuantity> items) {
}
