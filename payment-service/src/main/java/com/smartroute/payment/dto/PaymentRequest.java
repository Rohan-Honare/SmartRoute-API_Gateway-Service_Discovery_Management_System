package com.smartroute.payment.dto;

import com.smartroute.payment.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/payments. Deliberately has no card fields: this service is a simulation
 * and must never receive card numbers, CVVs or any other payment credentials.
 */
public record PaymentRequest(
        @NotNull(message = "orderId is required")
        @Positive(message = "orderId must be positive")
        Long orderId,

        @NotNull(message = "method is required")
        PaymentMethod method,

        SimulatedOutcome simulateOutcome,

        @Size(max = 64, message = "idempotencyKey must be at most 64 characters")
        String idempotencyKey) {
}
