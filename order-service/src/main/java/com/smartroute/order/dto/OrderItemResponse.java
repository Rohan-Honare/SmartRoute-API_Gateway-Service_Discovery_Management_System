package com.smartroute.order.dto;

import com.smartroute.order.entity.OrderItem;

import java.math.BigDecimal;

/** One order line as returned to clients. */
public record OrderItemResponse(Long productId, String productName, BigDecimal unitPrice, int quantity,
                                BigDecimal lineTotal) {

    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(item.getProductId(), item.getProductName(), item.getUnitPrice(),
                item.getQuantity(), item.getLineTotal());
    }
}
