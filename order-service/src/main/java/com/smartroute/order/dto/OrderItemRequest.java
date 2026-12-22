package com.smartroute.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** One requested line of a new order. */
public record OrderItemRequest(
        @NotNull(message = "productId is required") Long productId,
        @NotNull(message = "quantity is required")
        @Min(value = 1, message = "quantity must be at least 1")
        @Max(value = 100, message = "quantity must be at most 100") Integer quantity) {
}
