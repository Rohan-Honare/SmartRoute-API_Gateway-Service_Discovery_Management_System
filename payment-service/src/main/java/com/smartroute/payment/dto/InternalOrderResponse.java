package com.smartroute.payment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/** Answer of order-service GET /internal/orders/{id} (contract section 10). Unknown fields are ignored. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InternalOrderResponse(
        Long id,
        Long userId,
        String status,
        BigDecimal totalAmount,
        String currency) {
}
