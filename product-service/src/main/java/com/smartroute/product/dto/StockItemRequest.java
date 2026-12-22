package com.smartroute.product.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** One line of a reserve/release call. */
public record StockItemRequest(
        @NotNull Long productId,
        @NotNull @Min(1) Integer quantity) {
}
