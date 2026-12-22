package com.smartroute.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Body of POST /api/orders. Duplicate products are merged by the service. */
public record OrderCreateRequest(
        @NotNull(message = "items are required")
        @Size(min = 1, max = 50, message = "an order needs between 1 and 50 items")
        List<@NotNull(message = "item must not be null") @Valid OrderItemRequest> items,
        @NotBlank(message = "shippingAddress is required")
        @Size(min = 5, max = 500, message = "shippingAddress must be between 5 and 500 characters")
        String shippingAddress) {
}
