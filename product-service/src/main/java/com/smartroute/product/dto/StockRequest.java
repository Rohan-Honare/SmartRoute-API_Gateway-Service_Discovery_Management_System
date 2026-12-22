package com.smartroute.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Body of POST /internal/products/reserve and /release. */
public record StockRequest(
        @NotEmpty @Valid List<StockItemRequest> items) {
}
