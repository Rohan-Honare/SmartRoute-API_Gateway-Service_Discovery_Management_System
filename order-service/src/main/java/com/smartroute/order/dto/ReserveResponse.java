package com.smartroute.order.dto;

import java.util.List;

/** Response of product-service /internal/products/reserve. */
public record ReserveResponse(List<ReservedItem> items) {
}
