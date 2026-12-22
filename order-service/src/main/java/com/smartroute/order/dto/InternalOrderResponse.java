package com.smartroute.order.dto;

import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderStatus;

import java.math.BigDecimal;

/** Small order view for other services (payment-service). */
public record InternalOrderResponse(Long id, Long userId, OrderStatus status, BigDecimal totalAmount, String currency) {

    public static InternalOrderResponse from(Order order) {
        return new InternalOrderResponse(order.getId(), order.getUserId(), order.getStatus(),
                order.getTotalAmount(), order.getCurrency());
    }
}
