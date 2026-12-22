package com.smartroute.order.dto;

import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Full order as returned to clients. Must be built inside a transaction (items are lazy). */
public record OrderResponse(
        Long id,
        Long userId,
        String userEmail,
        OrderStatus status,
        BigDecimal totalAmount,
        String currency,
        String shippingAddress,
        Long paymentId,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order order) {
        List<OrderItemResponse> items = order.getItems().stream().map(OrderItemResponse::from).toList();
        return new OrderResponse(order.getId(), order.getUserId(), order.getUserEmail(), order.getStatus(),
                order.getTotalAmount(), order.getCurrency(), order.getShippingAddress(), order.getPaymentId(),
                items, order.getCreatedAt(), order.getUpdatedAt());
    }
}
