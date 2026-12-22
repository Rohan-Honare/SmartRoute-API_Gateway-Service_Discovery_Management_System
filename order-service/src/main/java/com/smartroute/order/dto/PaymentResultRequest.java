package com.smartroute.order.dto;

import com.smartroute.order.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /internal/orders/{id}/payment-result sent by payment-service. */
public record PaymentResultRequest(
        @NotNull(message = "status is required") OrderStatus status,
        @NotNull(message = "paymentId is required") Long paymentId) {
}
