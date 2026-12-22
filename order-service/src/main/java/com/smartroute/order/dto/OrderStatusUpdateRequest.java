package com.smartroute.order.dto;

import com.smartroute.order.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/orders/{id}/status (admin). Only SHIPPED, DELIVERED and CANCELLED are accepted. */
public record OrderStatusUpdateRequest(@NotNull(message = "status is required") OrderStatus status) {
}
