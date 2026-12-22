package com.smartroute.product.dto;

import java.util.List;

/** Response of POST /internal/products/reserve. */
public record ReserveResponse(List<ReservedItemResponse> items) {
}
